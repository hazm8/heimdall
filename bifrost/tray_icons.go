package main

import (
	"encoding/binary"
	"math"
)

// The tray mark is the mockup's Bifrost arch with a state-coloured dot. It is
// drawn here rather than shipped as four binaries, so the colours have one
// source and a test can read them back out of the ICO (#78).
const iconSize = 32

type rgba struct{ r, g, b, a uint8 }

type canvas struct {
	w, h int
	pix  []rgba
}

func newCanvas(w, h int) *canvas { return &canvas{w: w, h: h, pix: make([]rgba, w*h)} }

// over blends src onto the canvas with src-over alpha.
func (c *canvas) over(x, y int, src rgba) {
	if x < 0 || y < 0 || x >= c.w || y >= c.h || src.a == 0 {
		return
	}
	dst := &c.pix[y*c.w+x]
	sa := float64(src.a) / 255
	da := float64(dst.a) / 255
	outA := sa + da*(1-sa)
	if outA == 0 {
		return
	}
	blend := func(s, d uint8) uint8 {
		return uint8((float64(s)*sa + float64(d)*da*(1-sa)) / outA)
	}
	*dst = rgba{blend(src.r, dst.r), blend(src.g, dst.g), blend(src.b, dst.b), uint8(outA * 255)}
}

// stroke paints a round-capped line of radius r.
func (c *canvas) stroke(x0, y0, x1, y1, r float64, col rgba) {
	minX := int(math.Floor(math.Min(x0, x1) - r))
	maxX := int(math.Ceil(math.Max(x0, x1) + r))
	minY := int(math.Floor(math.Min(y0, y1) - r))
	maxY := int(math.Ceil(math.Max(y0, y1) + r))
	for y := minY; y <= maxY; y++ {
		for x := minX; x <= maxX; x++ {
			d := distanceToSegment(float64(x)+0.5, float64(y)+0.5, x0, y0, x1, y1)
			if d <= r {
				c.over(x, y, col)
			}
		}
	}
}

func (c *canvas) cubic(x0, y0, x1, y1, x2, y2, x3, y3, r float64, col rgba) {
	const steps = 24
	px, py := x0, y0
	for i := 1; i <= steps; i++ {
		t := float64(i) / steps
		u := 1 - t
		x := u*u*u*x0 + 3*u*u*t*x1 + 3*u*t*t*x2 + t*t*t*x3
		y := u*u*u*y0 + 3*u*u*t*y1 + 3*u*t*t*y2 + t*t*t*y3
		c.stroke(px, py, x, y, r, col)
		px, py = x, y
	}
}

func (c *canvas) disc(cx, cy, r float64, col rgba) {
	for y := int(cy - r - 1); y <= int(cy+r+1); y++ {
		for x := int(cx - r - 1); x <= int(cx+r+1); x++ {
			dx, dy := float64(x)+0.5-cx, float64(y)+0.5-cy
			if dx*dx+dy*dy <= r*r {
				c.over(x, y, col)
			}
		}
	}
}

func distanceToSegment(px, py, x0, y0, x1, y1 float64) float64 {
	dx, dy := x1-x0, y1-y0
	if dx == 0 && dy == 0 {
		return math.Hypot(px-x0, py-y0)
	}
	t := ((px-x0)*dx + (py-y0)*dy) / (dx*dx + dy*dy)
	if t < 0 {
		t = 0
	} else if t > 1 {
		t = 1
	}
	return math.Hypot(px-(x0+t*dx), py-(y0+t*dy))
}

func hexColour(hex uint32) rgba {
	return rgba{uint8(hex >> 16), uint8(hex >> 8), uint8(hex), 0xFF}
}

// iconColours are the four tints from the mockup's tray bar.
func iconColours(t iconTint) (arch, strut, dot rgba) {
	switch t {
	case tintConnected:
		return hexColour(0xF2D42E), hexColour(0x3D8BB8), hexColour(0xA8CCE6)
	case tintListening:
		return hexColour(0xF2D42E), hexColour(0x3D8BB8), hexColour(0x5D6874)
	case tintWaiting:
		return hexColour(0x7E8A96), hexColour(0x4A5560), hexColour(0xD99900)
	default:
		return hexColour(0x4A5560), hexColour(0x333B44), hexColour(0xE8543A)
	}
}

func drawIcon(t iconTint) *canvas {
	arch, strut, dot := iconColours(t)
	c := newCanvas(iconSize, iconSize)
	const s = iconSize / 24.0
	line := func(x0, y0, x1, y1 float64, col rgba) {
		c.stroke(x0*s, y0*s, x1*s, y1*s, 1.05*s, col)
	}
	// The arch: two legs and the curve across the top.
	line(4, 11.5, 4, 19, arch)
	c.cubic(4*s, 11.5*s, 4*s, 7*s, 7.6*s, 3.8*s, 12*s, 3.8*s, 1.05*s, arch)
	c.cubic(12*s, 3.8*s, 16.4*s, 3.8*s, 20*s, 7*s, 20*s, 11.5*s, 1.05*s, arch)
	line(20, 11.5, 20, 19, arch)
	line(12, 9.2, 12, 19, strut)
	line(2, 19, 22, 19, arch)

	// The state dot, bottom-right, with a dark ring so it reads on the arch.
	c.disc(25.5, 25.5, 5.6, hexColour(0x14181D))
	c.disc(25.5, 25.5, 4.2, dot)
	return c
}

// trayIcon renders the ICO systray.SetIcon expects on Windows.
func trayIcon(t iconTint) []byte { return encodeICO(drawIcon(t)) }

// encodeICO wraps a 32-bit RGBA canvas in a one-image ICO file.
func encodeICO(c *canvas) []byte {
	const (
		headerLen = 6 + 16
		dibLen    = 40
		pixelLen  = iconSize * iconSize * 4
		maskLen   = iconSize * 4 // 1 bit per pixel, rows padded to 4 bytes
	)
	out := make([]byte, headerLen+dibLen+pixelLen+maskLen)
	le := binary.LittleEndian
	le.PutUint16(out[0:], 0)   // reserved
	le.PutUint16(out[2:], 1)   // type: icon
	le.PutUint16(out[4:], 1)   // one image
	out[6] = iconSize          // width
	out[7] = iconSize          // height
	out[8] = 0                 // palette colours
	out[9] = 0                 // reserved
	le.PutUint16(out[10:], 1)  // colour planes
	le.PutUint16(out[12:], 32) // bits per pixel
	le.PutUint32(out[14:], uint32(dibLen+pixelLen+maskLen))
	le.PutUint32(out[18:], headerLen)

	dib := out[headerLen:]
	le.PutUint32(dib[0:], dibLen)
	le.PutUint32(dib[4:], iconSize)
	le.PutUint32(dib[8:], iconSize*2) // XOR + AND masks
	le.PutUint16(dib[12:], 1)         // planes
	le.PutUint16(dib[14:], 32)        // bits per pixel
	le.PutUint32(dib[20:], pixelLen)

	pixels := dib[dibLen:]
	for y := 0; y < iconSize; y++ {
		for x := 0; x < iconSize; x++ {
			p := c.pix[(iconSize-1-y)*iconSize+x] // bottom-up
			off := (y*iconSize + x) * 4
			pixels[off], pixels[off+1], pixels[off+2], pixels[off+3] = p.b, p.g, p.r, p.a
		}
	}
	// The AND mask stays zero: the 32-bit alpha channel carries transparency.
	return out
}
