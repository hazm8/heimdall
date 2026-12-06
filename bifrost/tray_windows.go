//go:build windows

package main

import (
	"log"
	"os"
	"path/filepath"
	"runtime"
	"sync"
	"sync/atomic"
	"time"
	"unsafe"

	"fyne.io/systray"
	webview2 "github.com/jchv/go-webview2"
	"golang.org/x/sys/windows"
)

// Win32 bits go-webview2 does not expose. The window is made borderless after
// creation and positioned by hand, so the pop-up sits against the screen edge
// like the mockup rather than wherever a default overlapped window lands.
var (
	gwlStyle   = int32(-16)
	gwlExStyle = int32(-20)
)

const (
	wsCaption    = 0x00C00000
	wsThickFrame = 0x00040000
	wsSysMenu    = 0x00080000
	wsMinimize   = 0x00020000
	wsMaximize   = 0x00010000
	wsPopup      = 0x80000000
	wsExToolWnd  = 0x00000080

	swHide = 0
	swShow = 5

	hwndTopmost    = ^uintptr(0) // (HWND)-1
	swpNoZOrder    = 0x0004
	swpNoActivate  = 0x0010
	swpFrameChange = 0x0020
	swpShowWindow  = 0x0040
	spiGetWorkArea = 0x0030

	popupWidth  = 340
	popupMargin = 12
)

var (
	user32                  = windows.NewLazySystemDLL("user32.dll")
	procShowWindow          = user32.NewProc("ShowWindow")
	procGetForegroundWindow = user32.NewProc("GetForegroundWindow")
	procSetForegroundWindow = user32.NewProc("SetForegroundWindow")
	procGetWindowLongW      = user32.NewProc("GetWindowLongW")
	procSetWindowLongW      = user32.NewProc("SetWindowLongW")
	procSetWindowPos        = user32.NewProc("SetWindowPos")
	procSystemParameters    = user32.NewProc("SystemParametersInfoW")
)

// startTray puts Bifrost in the notification area. It returns immediately: the
// systray and WebView2 message loops live on their own locked OS threads while
// the daemon keeps serving.
func startTray(ctrl *trayController, dataDir string) {
	t := &windowsTray{ctrl: ctrl, dataDir: dataDir, ready: make(chan struct{})}
	go func() {
		runtime.LockOSThread()
		systray.Run(t.onReady, nil)
		os.Exit(0) // Quit was chosen; the daemon goes with its tray.
	}()
}

type windowsTray struct {
	ctrl    *trayController
	dataDir string

	createOnce sync.Once
	ready      chan struct{}

	mu       sync.Mutex
	view     webview2.WebView
	hwnd     uintptr
	lastHTML string

	visible atomic.Bool
	icon    atomic.Int32
	height  atomic.Int32
}

func (t *windowsTray) onReady() {
	systray.SetTooltip("Bifrost")
	systray.SetIcon(trayIcon(tintWaiting))
	t.icon.Store(int32(tintWaiting))
	systray.SetOnTapped(t.toggle)

	quit := systray.AddMenuItem("Quit", "Stop Bifrost")
	go func() {
		<-quit.ClickedCh
		t.ctrl.status.stopped("stopped from the tray")
		systray.Quit()
	}()

	go t.watch()
}

func (t *windowsTray) watch() {
	ticker := time.NewTicker(2 * time.Second)
	defer ticker.Stop()
	for range ticker.C {
		m := t.ctrl.model()
		tint := tintFor(m.State)
		if t.icon.Swap(int32(tint)) != int32(tint) {
			systray.SetIcon(trayIcon(tint))
		}
		systray.SetTooltip("Bifrost — " + m.Headline)
		if t.visible.Load() {
			t.push()
		}
	}
}

func (t *windowsTray) toggle() {
	if t.visible.Load() {
		t.hide()
		return
	}
	t.visible.Store(true)
	t.ensure()
	go func() {
		<-t.ready
		if t.ctrl.hermesStale(2 * time.Minute) {
			t.ctrl.probeHermes()
		}
		t.push()
		t.mu.Lock()
		hwnd := t.hwnd
		t.mu.Unlock()
		t.dispatch(func() {
			t.place(hwnd)
			showWindow(hwnd, swShow)
			setForeground(hwnd)
		})
		t.watchFocus()
	}()
}

func (t *windowsTray) ensure() {
	t.createOnce.Do(func() {
		go t.create()
	})
}

// create builds the one hidden WebView2 window the pop-up is drawn in. It is
// created lazily so a PC that never clicks the tray pays nothing for it.
func (t *windowsTray) create() {
	runtime.LockOSThread()
	view := webview2.NewWithOptions(webview2.WebViewOptions{
		AutoFocus: true,
		DataPath:  filepath.Join(t.dataDir, "webview2"),
		WindowOptions: webview2.WindowOptions{
			Title:  "Bifrost",
			Width:  popupWidth,
			Height: 420,
		},
	})
	if view == nil {
		log.Printf("bifrost: no pop-up: WebView2 could not create a window (is the WebView2 runtime installed? data directory %s); the tray icon and `bifrost status` still show the state", t.dataDir)
		close(t.ready)
		return
	}
	hwnd := uintptr(view.Window())
	stripFrame(hwnd)
	showWindow(hwnd, swHide)

	_ = view.Bind("bifrostHide", func() { t.hide() })
	_ = view.Bind("bifrostCancel", func() {
		t.ctrl.cancel()
		t.push()
		t.resize(0)
	})
	_ = view.Bind("bifrostPair", func() {
		if err := t.ctrl.newCode(); err != nil {
			t.ctrl.pairFailed(err)
		}
		t.push()
		t.resize(0)
	})
	_ = view.Bind("bifrostResize", func(height int) { t.resize(height) })

	html := t.ctrl.html()
	view.SetHtml(html)

	t.mu.Lock()
	t.view, t.hwnd, t.lastHTML = view, hwnd, html
	t.mu.Unlock()
	close(t.ready)
	view.Run()
}

func (t *windowsTray) push() {
	t.mu.Lock()
	view, html := t.view, t.ctrl.html()
	if view == nil {
		t.mu.Unlock()
		return
	}
	if html == t.lastHTML {
		t.mu.Unlock()
		return
	}
	t.lastHTML = html
	t.mu.Unlock()
	view.Dispatch(func() { view.SetHtml(html) })
}

func (t *windowsTray) hide() {
	if !t.visible.Swap(false) {
		return
	}
	t.mu.Lock()
	hwnd := t.hwnd
	t.mu.Unlock()
	t.dispatch(func() { showWindow(hwnd, swHide) })
}

func (t *windowsTray) resize(height int) {
	t.mu.Lock()
	hwnd := t.hwnd
	t.mu.Unlock()
	if height <= 0 {
		height = int(t.height.Load())
	}
	if height <= 0 {
		height = 420
	}
	t.height.Store(int32(height))
	t.dispatch(func() { t.placeSize(hwnd, height) })
}

func (t *windowsTray) dispatch(f func()) {
	t.mu.Lock()
	view := t.view
	t.mu.Unlock()
	if view != nil {
		view.Dispatch(f)
	}
}

// watchFocus closes the pop-up when it loses focus, as the mockup's behaviour
// asks (#78). Polling is enough here: the window is small, and it costs one
// GetForegroundWindow every 200 ms only while it is open. It only starts
// counting once the window has actually held focus, so a refused
// SetForegroundWindow leaves the pop-up open instead of flashing it away.
func (t *windowsTray) watchFocus() {
	time.Sleep(300 * time.Millisecond)
	hadFocus := false
	for t.visible.Load() {
		t.mu.Lock()
		hwnd := t.hwnd
		t.mu.Unlock()
		if hwnd == 0 {
			return
		}
		if getForeground() == hwnd {
			hadFocus = true
		} else if hadFocus {
			t.hide()
			return
		}
		time.Sleep(200 * time.Millisecond)
	}
}

// place puts the window at the bottom-right of the work area, above the taskbar.
func (t *windowsTray) place(hwnd uintptr) {
	var r windows.Rect
	procSystemParameters.Call(spiGetWorkArea, 0, uintptr(unsafe.Pointer(&r)), 0)
	height := t.currentHeight()
	x := int(r.Right) - popupWidth - popupMargin
	y := int(r.Bottom) - height - popupMargin
	procSetWindowPos.Call(hwnd, hwndTopmost, uintptr(x), uintptr(y),
		uintptr(popupWidth), uintptr(height), swpShowWindow|swpNoZOrder|swpNoActivate|swpFrameChange)
}

func (t *windowsTray) placeSize(hwnd uintptr, height int) {
	var r windows.Rect
	procSystemParameters.Call(spiGetWorkArea, 0, uintptr(unsafe.Pointer(&r)), 0)
	x := int(r.Right) - popupWidth - popupMargin
	y := int(r.Bottom) - height - popupMargin
	procSetWindowPos.Call(hwnd, hwndTopmost, uintptr(x), uintptr(y),
		uintptr(popupWidth), uintptr(height), swpNoActivate|swpNoZOrder)
}

func (t *windowsTray) currentHeight() int {
	if h := int(t.height.Load()); h > 0 {
		return h
	}
	return 420
}

func stripFrame(hwnd uintptr) {
	style, _, _ := procGetWindowLongW.Call(hwnd, uintptr(int32(gwlStyle)))
	style &^= wsCaption | wsThickFrame | wsSysMenu | wsMinimize | wsMaximize
	style |= wsPopup
	procSetWindowLongW.Call(hwnd, uintptr(int32(gwlStyle)), style)
	exStyle, _, _ := procGetWindowLongW.Call(hwnd, uintptr(int32(gwlExStyle)))
	exStyle |= wsExToolWnd
	procSetWindowLongW.Call(hwnd, uintptr(int32(gwlExStyle)), exStyle)
}

func showWindow(hwnd uintptr, cmd int) { procShowWindow.Call(hwnd, uintptr(cmd)) }

func setForeground(hwnd uintptr) { procSetForegroundWindow.Call(hwnd) }

func getForeground() uintptr {
	r, _, _ := procGetForegroundWindow.Call()
	return r
}
