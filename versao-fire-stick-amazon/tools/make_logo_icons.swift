// Gera o ícone e o banner do app a partir do logotipo (rinoceronte na poltrona).
// Uso (na pasta da versão):  swift tools/make_logo_icons.swift
// Entrada: tools/logo/rinostick-logo-original.png (logo com fundo preto em volta)
// Saída:   tools/logo/rinostick-logo.png (recortado, cantos transparentes, 1024 px)
//          res/drawable-xxxhdpi/rinostick_icon.png (192 px)
//          res/drawable-xhdpi/rinostick_banner.png (640x360 px: logo + "RinoStick")
import AppKit
import CoreText

func load(_ path: String) -> CGImage {
    let d = try! Data(contentsOf: URL(fileURLWithPath: path))
    return NSBitmapImageRep(data: d)!.cgImage!
}

func save(_ img: CGImage, _ path: String) {
    try? FileManager.default.createDirectory(atPath: (path as NSString).deletingLastPathComponent, withIntermediateDirectories: true)
    try! NSBitmapImageRep(cgImage: img).representation(using: .png, properties: [:])!.write(to: URL(fileURLWithPath: path))
    print("ok:", path)
}

func context(_ w: Int, _ h: Int) -> CGContext {
    CGContext(data: nil, width: w, height: h, bitsPerComponent: 8, bytesPerRow: w * 4,
              space: CGColorSpace(name: CGColorSpace.sRGB)!, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)!
}

// 1) Tira o preto de fora: preenche a partir dos cantos tudo que não é a borda branca.
//    Nos pixels de transição (cinza entre o preto e o branco), vira branco com
//    transparência proporcional, para a borda ficar lisa.
let src = load("tools/logo/rinostick-logo-original.png")
let W = src.width, H = src.height
let ctx = context(W, H)
ctx.draw(src, in: CGRect(x: 0, y: 0, width: W, height: H))
let px = ctx.data!.bindMemory(to: UInt8.self, capacity: W * H * 4)
func mx(_ i: Int) -> Int { max(Int(px[i * 4]), Int(px[i * 4 + 1]), Int(px[i * 4 + 2])) }
var seen = [Bool](repeating: false, count: W * H)
var stack = [0, W - 1, (H - 1) * W, H * W - 1]
while let i = stack.popLast() {
    if seen[i] || mx(i) >= 250 { continue }
    seen[i] = true
    // o "preto" do arquivo tem ruído (até ~60): abaixo disso vira transparente
    let a = UInt8(max(0, min(255, (mx(i) - 60) * 255 / (250 - 60))))
    px[i * 4] = a; px[i * 4 + 1] = a; px[i * 4 + 2] = a; px[i * 4 + 3] = a // branco pré-multiplicado
    let x = i % W, y = i / W
    if x > 0 { stack.append(i - 1) }
    if x < W - 1 { stack.append(i + 1) }
    if y > 0 { stack.append(i - W) }
    if y < H - 1 { stack.append(i + W) }
}
var x0 = W, y0 = H, x1 = 0, y1 = 0
for y in 0..<H { for x in 0..<W where px[(y * W + x) * 4 + 3] > 8 {
    x0 = min(x0, x); x1 = max(x1, x); y0 = min(y0, y); y1 = max(y1, y)
} }
let clean = ctx.makeImage()!.cropping(to: CGRect(x: x0, y: y0, width: x1 - x0 + 1, height: y1 - y0 + 1))!
print("recorte:", clean.width, "x", clean.height)

// Cores do próprio logo (azul-marinho do fundo e laranja)
func color(_ fx: CGFloat, _ fy: CGFloat) -> CGColor {
    let c = context(1, 1)
    c.draw(clean, in: CGRect(x: -fx * CGFloat(clean.width), y: -(1 - fy) * CGFloat(clean.height),
                             width: CGFloat(clean.width), height: CGFloat(clean.height)))
    let p = c.data!.bindMemory(to: UInt8.self, capacity: 4)
    print(String(format: "cor em (%.2f, %.2f): #%02X%02X%02X", fx, fy, p[0], p[1], p[2]))
    return CGColor(srgbRed: CGFloat(p[0]) / 255, green: CGFloat(p[1]) / 255, blue: CGFloat(p[2]) / 255, alpha: 1)
}
let navy = color(0.12, 0.12)
let orange = color(0.88, 0.88)

func scaled(_ img: CGImage, _ w: Int, _ h: Int, pad: CGFloat = 0) -> CGImage {
    let c = context(w, h)
    c.interpolationQuality = .high
    // mantém a proporção do logo (centralizado)
    let k = min((CGFloat(w) - 2 * pad) / CGFloat(img.width), (CGFloat(h) - 2 * pad) / CGFloat(img.height))
    let dw = CGFloat(img.width) * k, dh = CGFloat(img.height) * k
    c.draw(img, in: CGRect(x: (CGFloat(w) - dw) / 2, y: (CGFloat(h) - dh) / 2, width: dw, height: dh))
    return c.makeImage()!
}

save(scaled(clean, 1024, 1024), "tools/logo/rinostick-logo.png")
save(scaled(clean, 192, 192, pad: 4), "res/drawable-xxxhdpi/rinostick_icon.png")

// 2) Banner 640x360: fundo azul-marinho do logo, logo à esquerda e "RinoStick" ao lado.
let fontURL = URL(fileURLWithPath: "assets/fonts/Inter-Bold.ttf") as CFURL
CTFontManagerRegisterFontsForURL(fontURL, .process, nil)
let bw = 640, bh = 360
let b = context(bw, bh)
b.setFillColor(navy)
b.fill(CGRect(x: 0, y: 0, width: bw, height: bh))
// leve brilho no canto, para não ficar chapado
let glow = CGGradient(colorsSpace: CGColorSpace(name: CGColorSpace.sRGB)!,
                      colors: [CGColor(srgbRed: 1, green: 1, blue: 1, alpha: 0.10), CGColor(srgbRed: 1, green: 1, blue: 1, alpha: 0)] as CFArray,
                      locations: [0, 1])!
b.drawRadialGradient(glow, startCenter: CGPoint(x: 120, y: 300), startRadius: 0, endCenter: CGPoint(x: 120, y: 300), endRadius: 420, options: [])
let logoSide: CGFloat = 250
b.interpolationQuality = .high
let lw = logoSide * CGFloat(clean.width) / CGFloat(clean.height)
b.draw(clean, in: CGRect(x: 44, y: (CGFloat(bh) - logoSide) / 2, width: lw, height: logoSide))
func makeLine(_ size: CGFloat) -> CTLine {
let font = CTFontCreateWithName("Inter-Bold" as CFString, size, nil)
let text = NSMutableAttributedString()
text.append(NSAttributedString(string: "Rino", attributes: [.init(kCTFontAttributeName as String): font, .init(kCTForegroundColorAttributeName as String): CGColor(srgbRed: 1, green: 1, blue: 1, alpha: 1)]))
text.append(NSAttributedString(string: "Stick", attributes: [.init(kCTFontAttributeName as String): font, .init(kCTForegroundColorAttributeName as String): orange]))
return CTLineCreateWithAttributedString(text)
}
let left: CGFloat = 44 + lw + 26
let room = CGFloat(bw) - left - 30
var size: CGFloat = 72
var line = makeLine(size)
while CGFloat(CTLineGetTypographicBounds(line, nil, nil, nil)) > room { size -= 1; line = makeLine(size) }
print("texto do banner:", size, "px")
var asc: CGFloat = 0, desc: CGFloat = 0
let tw = CGFloat(CTLineGetTypographicBounds(line, &asc, &desc, nil))
b.textPosition = CGPoint(x: left + (room - tw) / 2, y: (CGFloat(bh) - (asc - desc)) / 2 + 4)
CTLineDraw(line, b)
save(b.makeImage()!, "res/drawable-xhdpi/rinostick_banner.png")
