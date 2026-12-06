package main

import (
	"bytes"
	_ "embed"
	"encoding/base64"
	"html/template"
	"sync"
	"time"
)

// The mockup's own fonts, copied out of docs/mockup/bifrost-tray-v2.html so the
// pop-up looks the same on a PC where IBM Plex is not installed.
//
//go:embed assets/ibm-plex-sans.woff2
var ibmPlexSans []byte

//go:embed assets/ibm-plex-mono.woff2
var ibmPlexMono []byte

var fontCSS = sync.OnceValue(func() template.CSS {
	sans := base64.StdEncoding.EncodeToString(ibmPlexSans)
	mono := base64.StdEncoding.EncodeToString(ibmPlexMono)
	return template.CSS(`@font-face{font-family:"IBM Plex Sans";font-style:normal;font-weight:100 700;font-display:block;src:url(data:font/woff2;base64,` + sans + `) format("woff2")}
@font-face{font-family:"IBM Plex Mono";font-style:normal;font-weight:600;font-display:block;src:url(data:font/woff2;base64,` + mono + `) format("woff2")}`)
})

// trayPage is one rendering of the pop-up: the current state, or the Pairing
// Code it is showing instead.
type trayPage struct {
	Model     trayModel
	Now       time.Time
	Pairing   bool
	Code      string
	Expires   time.Time
	PairError string

	// Filled by renderPopup; they are here so the template stays declarative.
	FontCSS     template.CSS
	DotClass    string
	StateCaps   string
	Subtitle    []subtitlePart
	HermesLabel string
	GroupedCode string
	CanPair     bool
	ArchColor   string
	StrutColor  string
	ExpiryText  string
	ExpiresAttr string
}

// subtitlePart is one run of the line under the headline. Bold is the part the
// mockup draws in <b>, in the mist tone rather than --dim.
type subtitlePart struct {
	Text string
	Bold bool
}

// subtitle says when the Thor was last here, in the mockup's order and with
// its emphasis: state A lifts the Device name, state C lifts the time.
func (m trayModel) subtitle() []subtitlePart {
	if m.Device == nil {
		return []subtitlePart{{Text: m.Seen.String()}}
	}
	if m.State == stateConnected {
		return []subtitlePart{
			{Text: m.Device.Name, Bold: true},
			{Text: " · " + roleLabel(m.Device.Role) + " · " + m.Seen.String()},
		}
	}
	parts := []subtitlePart{{Text: m.Seen.Lead}}
	if m.Seen.Bold != "" {
		parts = append(parts, subtitlePart{Text: m.Seen.Bold, Bold: true})
	}
	return append(parts, subtitlePart{Text: " · " + m.Device.Name})
}

func renderPopup(p trayPage) string {
	p.FontCSS = fontCSS()
	p.DotClass = p.Model.State.dotClass()
	p.StateCaps = p.Model.State.statusWord()
	p.HermesLabel = p.Model.Hermes.label()
	p.CanPair = p.Model.Device != nil
	p.GroupedCode = groupPairCode(p.Code)
	p.ArchColor, p.StrutColor = p.Model.State.archColours()
	p.Subtitle = p.Model.subtitle()
	if !p.Expires.IsZero() {
		p.ExpiryText = "expires " + p.Expires.In(p.Now.Location()).Format("15:04")
		p.ExpiresAttr = p.Expires.UTC().Format(time.RFC3339)
	}
	var b bytes.Buffer
	if err := popupTemplate.Execute(&b, p); err != nil {
		return `<p>Bifrost could not draw its pop-up.</p>`
	}
	return b.String()
}

func (s trayState) dotClass() string {
	switch s {
	case stateConnected:
		return "live"
	case stateListening:
		return "listening"
	case stateWaiting:
		return "waiting"
	default:
		return "exited"
	}
}

func (s trayState) statusWord() string {
	switch s {
	case stateConnected:
		return "live"
	case stateListening:
		return "listening"
	case stateWaiting:
		return "waiting"
	default:
		return "exited"
	}
}

func (s trayState) archColours() (arch, strut string) {
	switch s {
	case stateConnected, stateListening:
		return "#F2D42E", "#3D8BB8"
	case stateWaiting:
		return "#7E8A96", "#4A5560"
	default:
		return "#4A5560", "#333B44"
	}
}

func (h hermesReadiness) label() string {
	switch {
	case !h.Known:
		return "checking…"
	case h.Ready:
		return "ready"
	default:
		return "not ready"
	}
}

// roleLabel is the mockup's capitalisation: the wire value is lower case.
func roleLabel(r Role) string {
	switch r {
	case Viewer:
		return "Viewer"
	case Operator:
		return "Operator"
	}
	return string(r)
}

var popupTemplate = template.Must(template.New("popup").Parse(`<!doctype html>
<html><head><meta charset="utf-8"><style>{{.FontCSS}}
*{margin:0;padding:0;box-sizing:border-box}
:root{--ground:#0E1013;--card:#12171D;--lift:#1C222A;--line:#242B33;--hair:#2C343E;--gold:#F2D42E;--wait:#D99900;--dim:#7E8A96;--ice:#3D8BB8;--ice-lt:#A8CCE6;--pearl:#F5F0E8;--mist:#C8D4E0;
--sans:'IBM Plex Sans','Segoe UI',sans-serif;--mono:'IBM Plex Mono',Consolas,monospace}
html,body{width:340px;overflow:hidden;background:var(--ground);color:var(--pearl);font-family:var(--sans);-webkit-font-smoothing:antialiased}
.pop{width:340px;background:var(--card);border:1px solid var(--hair);border-radius:12px;padding:16px 18px 16px}
.phead{display:flex;align-items:center;justify-content:space-between}
.row{display:flex;align-items:center}
.mono{font-family:var(--mono);font-variant-numeric:tabular-nums}
.caps{font-family:var(--mono);font-size:10.5px;letter-spacing:.16em;text-transform:uppercase;color:var(--dim)}
.caps.brand{color:var(--mist)}
.dot{width:7px;height:7px;border-radius:50%;display:inline-block}
.dot.live{background:var(--ice-lt)}
.dot.listening{border:1px solid var(--dim)}
.dot.waiting{background:var(--wait)}
.dot.exited{background:#E8543A}
.status{font-size:11px;color:var(--dim)}
.hero{font-size:22px;font-weight:500;margin-top:16px;letter-spacing:-.005em}
.hero.muted{color:var(--mist)}
.sub{font-family:var(--mono);font-size:12px;color:var(--dim);margin-top:4px}
.sub b{color:var(--mist);font-weight:400}
.link{display:flex;align-items:center;height:2px;margin:16px 0 12px}
.link .g{width:56px;height:2px;background:var(--gold)}.link .i{width:32px;height:2px;background:var(--ice)}
.link .rest{flex:1;height:1px;background:var(--hair);margin-left:3px}
.kv{display:flex;justify-content:space-between;font-size:12px;padding:5px 0}
.kv span:first-child{color:var(--dim)}.kv span:last-child{font-family:var(--mono);color:var(--mist)}
.btn{width:100%;margin-top:14px;height:34px;border:0;border-radius:6px;display:flex;align-items:center;justify-content:center;font-size:13px;font-weight:500;font-family:var(--sans);cursor:pointer}
.btn.primary{background:var(--gold);color:#14110A}
.btn.primary:disabled{background:var(--lift);color:var(--dim);cursor:default}
.btn.quiet{background:transparent;border:1px solid var(--hair);color:var(--mist)}
.hint{font-size:12px;color:var(--dim);margin-top:8px;line-height:1.45}
.reason{font-family:var(--mono);font-size:11px;color:var(--dim);margin-top:10px;line-height:1.45}
.error{font-size:12px;color:#E8543A;margin-top:10px;line-height:1.45}
.code{font-family:var(--mono);font-size:30px;font-weight:500;letter-spacing:.06em;margin-top:10px;color:var(--pearl)}
.count{height:2px;background:var(--line);margin-top:12px}.count div{height:2px;width:100%;background:var(--ice)}
.note{font-size:12px;color:var(--dim);margin-top:12px;line-height:1.45}
.note b{color:var(--mist);font-weight:400}
</style></head><body><div class="pop" id="pop">
<div class="phead"><div class="row" style="gap:10px"><svg width="18" height="18" viewBox="0 0 24 24" fill="none" aria-hidden="true"><path d="M4 19V11.5C4 7 7.6 3.8 12 3.8C16.4 3.8 20 7 20 11.5V19" stroke="{{.ArchColor}}" stroke-width="1.6"/><path d="M12 19V9.2" stroke="{{.StrutColor}}" stroke-width="1.6"/><path d="M2 19H22" stroke="{{.ArchColor}}" stroke-width="1.6"/></svg><span class="caps brand">Bifrost</span></div><span class="row" style="gap:7px"><span class="dot {{.DotClass}}"></span><span class="mono status">{{.StateCaps}}</span></span></div>
{{if .Pairing}}<div class="caps" style="margin-top:16px">Type this on the Thor</div>
<div class="code">{{.GroupedCode}}</div>
<div class="count" data-expires="{{.ExpiresAttr}}"><div data-bar></div></div>
<div class="sub" style="margin-top:8px"><span data-countdown>{{.ExpiryText}} · single use</span></div>
{{if .PairError}}<div class="error">{{.PairError}}</div>{{end}}
<div class="note">Pairing <b>{{with .Model.Device}}{{.Name}}{{end}}</b> again replaces its device token. The old one stops working once this code is used.</div>
<button class="btn quiet" data-action="cancel">Cancel</button>
{{else}}<div class="hero{{if ne .StateCaps "live"}} muted{{end}}">{{.Model.Headline}}</div>
<div class="sub">{{range .Subtitle}}{{if .Bold}}<b>{{.Text}}</b>{{else}}{{.Text}}{{end}}{{end}}</div>
<div class="link"><span class="g"></span><span class="i"></span><span class="rest"></span></div>
<div class="kv"><span>Hermes</span><span>{{.HermesLabel}}</span></div>
<div class="kv"><span>Address</span><span>{{.Model.Address}}</span></div>
{{if .Model.Reason}}<div class="reason">{{.Model.Reason}}</div>{{end}}
{{if .PairError}}<div class="error">{{.PairError}}</div>{{end}}
<button class="btn primary" data-action="pair"{{if not .CanPair}} disabled{{end}}>New Pairing Code</button>
{{if not .CanPair}}<div class="hint">No Device is paired yet. Run <b>bifrost pair --name &lt;device&gt;</b> on the PC first.</div>{{end}}
{{end}}</div>
<script>(function(){
var root=document.getElementById('pop');
function fit(){if(window.bifrostResize){window.bifrostResize(Math.ceil(root.getBoundingClientRect().height)+2);}}
window.addEventListener('load',fit);
window.addEventListener('resize',fit);
document.addEventListener('keydown',function(e){if((e.key==='Escape'||e.key==='Esc')&&window.bifrostHide){window.bifrostHide();}});
var pair=root.querySelector('[data-action=pair]');if(pair){pair.addEventListener('click',function(){if(!pair.disabled&&window.bifrostPair){window.bifrostPair();}});}
var cancel=root.querySelector('[data-action=cancel]');if(cancel){cancel.addEventListener('click',function(){if(window.bifrostCancel){window.bifrostCancel();}});}
var count=root.querySelector('[data-expires]');
if(count){var end=new Date(count.getAttribute('data-expires')).getTime();var bar=count.querySelector('[data-bar]');var label=count.querySelector('[data-countdown]');
function tick(){var left=Math.max(0,end-Date.now());var m=Math.floor(left/60000);var s=Math.floor(left%60000/1000);if(label){label.textContent=left>0?('expires in '+m+':'+('0'+s).slice(-2)+' · single use'):'expired · single use';}if(bar){bar.style.width=Math.min(100,left/300000*100)+'%';}}
tick();setInterval(tick,1000);}
})();</script>
</body></html>`))

// popupHTML is renderPopup for callers that hold a trayModel.
func popupHTML(m trayModel, now time.Time) string {
	return renderPopup(trayPage{Model: m, Now: now})
}
