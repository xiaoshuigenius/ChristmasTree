Add-Type -AssemblyName System.Drawing
$ErrorActionPreference = 'Stop'

$N = 1024
$S = 4
$W = $N * $S

$outDir = 'C:\pico\ChristmasTree\.scratch\app-icon-work'
New-Item -ItemType Directory -Path $outDir -Force | Out-Null

function Save-Downsampled($bmp, $path) {
    $small = New-Object System.Drawing.Bitmap($N, $N, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    $sg = [System.Drawing.Graphics]::FromImage($small)
    $sg.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
    $sg.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality
    $sg.CompositingQuality = [System.Drawing.Drawing2D.CompositingQuality]::HighQuality
    $sg.CompositingMode = [System.Drawing.Drawing2D.CompositingMode]::SourceCopy
    $dst = [System.Drawing.Rectangle]::new(0, 0, $N, $N)
    $src = [System.Drawing.Rectangle]::new(0, 0, $W, $W)
    $sg.DrawImage($bmp, $dst, $src, [System.Drawing.GraphicsUnit]::Pixel)
    $small.Save($path, [System.Drawing.Imaging.ImageFormat]::Png)
    $sg.Dispose()
    $small.Dispose()
}

function New-RoundPen($brush, $width) {
    $pen = New-Object System.Drawing.Pen($brush, $width)
    $pen.LineJoin = [System.Drawing.Drawing2D.LineJoin]::Round
    $pen.StartCap = [System.Drawing.Drawing2D.LineCap]::Round
    $pen.EndCap = [System.Drawing.Drawing2D.LineCap]::Round
    return $pen
}

function Fill-Radial($g, $x, $y, $w, $h, $centerColor, $edgeColor) {
    $p = New-Object System.Drawing.Drawing2D.GraphicsPath
    $p.AddEllipse($x, $y, $w, $h)
    $br = New-Object System.Drawing.Drawing2D.PathGradientBrush($p)
    $colors = New-Object 'System.Drawing.Color[]' $p.PointCount
    for ($i = 0; $i -lt $p.PointCount; $i++) { $colors[$i] = $edgeColor }
    $br.CenterColor = $centerColor
    $br.SurroundColors = $colors
    $g.FillEllipse($br, $x, $y, $w, $h)
    $br.Dispose()
    $p.Dispose()
}

function New-TierPath($cx, $apex, $base, $halfW) {
    $path = New-Object System.Drawing.Drawing2D.GraphicsPath
    $path.AddLine([System.Drawing.PointF]::new($cx, $apex), [System.Drawing.PointF]::new($cx + $halfW, $base))
    $path.AddBezier(
        [System.Drawing.PointF]::new($cx + $halfW, $base),
        [System.Drawing.PointF]::new($cx + $halfW * 0.45, ($base + 110)),
        [System.Drawing.PointF]::new(($cx - $halfW * 0.45), ($base + 110)),
        [System.Drawing.PointF]::new(($cx - $halfW), $base))
    $path.CloseFigure()
    return $path
}

$cx = 2048

$tiers = @(
    @{ apex = 1690; base = 3130; halfW = 520; ct = [System.Drawing.Color]::FromArgb(255, 20, 106, 64); cb = [System.Drawing.Color]::FromArgb(255, 38, 170, 100) },
    @{ apex = 1230; base = 2460; halfW = 428; ct = [System.Drawing.Color]::FromArgb(255, 17, 94, 55);  cb = [System.Drawing.Color]::FromArgb(255, 33, 154, 88) },
    @{ apex = 840;  base = 1820; halfW = 328; ct = [System.Drawing.Color]::FromArgb(255, 14, 80, 47);  cb = [System.Drawing.Color]::FromArgb(255, 29, 138, 80) }
)

# ============ background layer ============
$bgBmp = New-Object System.Drawing.Bitmap($W, $W, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
$bgG = [System.Drawing.Graphics]::FromImage($bgBmp)
$bgG.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
$bgG.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
$bgG.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality
$bgG.CompositingQuality = [System.Drawing.Drawing2D.CompositingQuality]::HighQuality
$bgG.Clear([System.Drawing.Color]::Transparent)

$circle = New-Object System.Drawing.Drawing2D.GraphicsPath
$circle.AddEllipse(0, 0, $W, $W)
$bgG.SetClip($circle)

$topColor = [System.Drawing.Color]::FromArgb(255, 27, 62, 106)
$botColor = [System.Drawing.Color]::FromArgb(255, 5, 14, 28)
$longRect = [System.Drawing.Rectangle]::new(0, [int](-0.28 * $W), $W, [int](1.56 * $W))
$bgGrad = New-Object System.Drawing.Drawing2D.LinearGradientBrush($longRect, $topColor, $botColor, [System.Drawing.Drawing2D.LinearGradientMode]::Vertical)
$bgG.FillRectangle($bgGrad, 0, 0, $W, $W)
$bgGrad.Dispose()

Fill-Radial $bgG 620 1980 2860 2860 ([System.Drawing.Color]::FromArgb(70, 82, 170, 132)) ([System.Drawing.Color]::FromArgb(0, 82, 170, 132))
Fill-Radial $bgG 0 0 $W $W ([System.Drawing.Color]::FromArgb(0, 0, 0, 0)) ([System.Drawing.Color]::FromArgb(105, 3, 8, 18))

$rnd = New-Object System.Random(20261225)
for ($i = 0; $i -lt 58; $i++) {
    $a = $rnd.NextDouble() * 2 * [Math]::PI
    $rad = [Math]::Sqrt($rnd.NextDouble()) * 1880
    $x = 2048 + [Math]::Cos($a) * $rad
    $y = 2048 + [Math]::Sin($a) * $rad
    if ($y -gt 3050) { continue }
    $size = 5 + $rnd.NextDouble() * 16
    $alpha = 80 + $rnd.Next(0, 110)
    $dot = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb($alpha, 226, 238, 255))
    $bgG.FillEllipse($dot, ($x - $size / 2), ($y - $size / 2), $size, $size)
    $dot.Dispose()
}

$bgG.ResetClip()
Save-Downsampled $bgBmp "$outDir\icon_bg.png"
$bgG.Dispose()
$bgBmp.Dispose()

# ============ foreground layer ============
$fgBmp = New-Object System.Drawing.Bitmap($W, $W, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
$g = [System.Drawing.Graphics]::FromImage($fgBmp)
$g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
$g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
$g.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality
$g.CompositingQuality = [System.Drawing.Drawing2D.CompositingQuality]::HighQuality
$g.Clear([System.Drawing.Color]::Transparent)

# trunk
$trunkBrush = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(255, 74, 50, 30))
$g.FillRectangle($trunkBrush, ($cx - 50), 3020, 100, 200)
$trunkBrush.Dispose()

# tiers: dark rim first, then gradient face
foreach ($t in $tiers) {
    $path = New-TierPath $cx $t.apex $t.base $t.halfW
    $rimPen = New-RoundPen (New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(255, 8, 52, 31))) 58
    $g.DrawPath($rimPen, $path)
    $rimPen.Dispose()

    $rect = [System.Drawing.Rectangle]::new(($cx - [int]$t.halfW), [int]$t.apex, ([int]$t.halfW * 2), ([int](($t.base - $t.apex) + 110)))
    $grad = New-Object System.Drawing.Drawing2D.LinearGradientBrush($rect, $t.ct, $t.cb, [System.Drawing.Drawing2D.LinearGradientMode]::Vertical)
    $g.FillPath($grad, $path)
    $grad.Dispose()
    $path.Dispose()
}

# snow band under the base
$snowPath = New-Object System.Drawing.Drawing2D.GraphicsPath
$snowPath.AddEllipse(($cx - 470), 3150, 940, 150)
$snowGrad = New-Object System.Drawing.Drawing2D.LinearGradientBrush(
    [System.Drawing.Rectangle]::new(($cx - 470), 3150, 940, 150),
    [System.Drawing.Color]::FromArgb(248, 252, 254, 255),
    [System.Drawing.Color]::FromArgb(190, 206, 228, 248),
    [System.Drawing.Drawing2D.LinearGradientMode]::Vertical)
$g.FillPath($snowGrad, $snowPath)
$snowGrad.Dispose()
$snowPath.Dispose()

# helper: point inside a tier
function Get-TierPoint($cx, $tier, $t, $angle, $inset) {
    $h = $tier.base - $tier.apex
    $y = $tier.apex + $t * $h
    $maxHalf = $tier.halfW * $t
    $x = $cx + [Math]::Cos($angle) * $maxHalf * $inset
    return @($x, $y)
}

# garland strands: horizontal waves across each tier
$strandLevels = @(0.42, 0.68, 0.92)
foreach ($tier in $tiers) {
    $h = $tier.base - $tier.apex
    foreach ($lvl in $strandLevels) {
        $beadCount = 10
        for ($k = 0; $k -lt $beadCount; $k++) {
            $u = ($k + 0.5) / $beadCount
            $halfAtLvl = $tier.halfW * $lvl
            $x = $cx + ($u - 0.5) * 2 * $halfAtLvl * 0.80
            $y = $tier.apex + $lvl * $h + [Math]::Sin($u * [Math]::PI * 1.7) * $h * 0.045

            $gsize = 86
            Fill-Radial $g ($x - $gsize / 2) ($y - $gsize / 2) $gsize $gsize ([System.Drawing.Color]::FromArgb(100, 255, 202, 120)) ([System.Drawing.Color]::FromArgb(0, 255, 202, 120))

            $core = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(242, 255, 248, 220))
            $g.FillEllipse($core, ($x - 14), ($y - 14), 28, 28)
            $core.Dispose()
        }
    }
}

# ornaments kept inside the tree silhouette
$ornamentDefs = @(
    @{ tier = 0; t = 0.52; a = 0.55; r = 56; c = [System.Drawing.Color]::FromArgb(255, 209, 43, 43) },
    @{ tier = 0; t = 0.78; a = 3.55; r = 50; c = [System.Drawing.Color]::FromArgb(255, 242, 190, 74) },
    @{ tier = 0; t = 0.34; a = 2.30; r = 44; c = [System.Drawing.Color]::FromArgb(255, 74, 144, 217) },
    @{ tier = 1; t = 0.55; a = 2.45; r = 50; c = [System.Drawing.Color]::FromArgb(255, 155, 77, 143) },
    @{ tier = 1; t = 0.80; a = 0.35; r = 46; c = [System.Drawing.Color]::FromArgb(255, 241, 228, 200) },
    @{ tier = 1; t = 0.28; a = 4.30; r = 38; c = [System.Drawing.Color]::FromArgb(255, 209, 43, 43) },
    @{ tier = 2; t = 0.62; a = 1.60; r = 38; c = [System.Drawing.Color]::FromArgb(255, 242, 190, 74) },
    @{ tier = 2; t = 0.30; a = 5.20; r = 32; c = [System.Drawing.Color]::FromArgb(255, 74, 144, 217) }
)

foreach ($o in $ornamentDefs) {
    $tier = $tiers[$o.tier]
    $pt = Get-TierPoint $cx $tier $o.t $o.a 0.62
    $x = $pt[0]
    $y = $pt[1]
    $r = $o.r

    $ballRect = [System.Drawing.Rectangle]::new(([int]($x - $r)), ([int]($y - $r)), ([int]($r * 2)), ([int]($r * 2)))
    $dark = [System.Drawing.Color]::FromArgb(255, [int]($o.c.R * 0.5), [int]($o.c.G * 0.5), [int]($o.c.B * 0.5))
    $ballGrad = New-Object System.Drawing.Drawing2D.LinearGradientBrush($ballRect, $o.c, $dark, [System.Drawing.Drawing2D.LinearGradientMode]::Vertical)
    $g.FillEllipse($ballGrad, $ballRect)
    $ballGrad.Dispose()

    $hl = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(185, 255, 255, 255))
    $g.FillEllipse($hl, ([int]($x - $r * 0.5)), ([int]($y - $r * 0.62)), ([int]($r * 0.52)), ([int]($r * 0.42)))
    $hl.Dispose()
}

# top star
Fill-Radial $g 1720 360 656 656 ([System.Drawing.Color]::FromArgb(95, 255, 226, 156)) ([System.Drawing.Color]::FromArgb(0, 255, 226, 156))

$starPts = New-Object 'System.Drawing.PointF[]' 10
$ang = -[Math]::PI / 2
$step = [Math]::PI / 5
for ($i = 0; $i -lt 10; $i++) {
    $r = if ($i % 2 -eq 0) { 150 } else { 63 }
    $starPts[$i] = [System.Drawing.PointF]::new($cx + [Math]::Cos($ang) * $r, 640 + [Math]::Sin($ang) * $r)
    $ang += $step
}
$starPath = New-Object System.Drawing.Drawing2D.GraphicsPath
$starPath.AddPolygon($starPts)
$starRect = [System.Drawing.Rectangle]::new(($cx - 156), (640 - 156), 312, 312)
$starGrad = New-Object System.Drawing.Drawing2D.LinearGradientBrush($starRect, [System.Drawing.Color]::FromArgb(255, 255, 246, 208), [System.Drawing.Color]::FromArgb(255, 224, 158, 44), [System.Drawing.Drawing2D.LinearGradientMode]::Vertical)
$g.FillPath($starGrad, $starPath)
$starPen = New-RoundPen $starGrad 44
$g.DrawPath($starPen, $starPath)
$starPen.Dispose()
$starGrad.Dispose()
$starPath.Dispose()

$g.Dispose()

# clip foreground to icon circle
$clipBmp = New-Object System.Drawing.Bitmap($W, $W, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
$cg = [System.Drawing.Graphics]::FromImage($clipBmp)
$cg.Clear([System.Drawing.Color]::Transparent)
$cg.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
$mask = New-Object System.Drawing.Drawing2D.GraphicsPath
$mask.AddEllipse(0, 0, $W, $W)
$cg.SetClip($mask)
$cg.DrawImageUnscaled($fgBmp, 0, 0)
$cg.Dispose()

Save-Downsampled $clipBmp "$outDir\icon_fg2.png"
$clipBmp.Dispose()
$fgBmp.Dispose()

# composite preview
$prev = New-Object System.Drawing.Bitmap($N, $N, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
$pg = [System.Drawing.Graphics]::FromImage($prev)
$pg.Clear([System.Drawing.Color]::Transparent)
$pg.CompositingQuality = [System.Drawing.Drawing2D.CompositingQuality]::HighQuality
$bgSmall = [System.Drawing.Image]::FromFile("$outDir\icon_bg.png")
$fgSmall = [System.Drawing.Image]::FromFile("$outDir\icon_fg2.png")
$pg.DrawImage($bgSmall, 0, 0, $N, $N)
$pg.DrawImage($fgSmall, 0, 0, $N, $N)
$pg.Dispose()
$prev.Save("$outDir\icon_preview.png", [System.Drawing.Imaging.ImageFormat]::Png)
$prev.Dispose()
$bgSmall.Dispose()
$fgSmall.Dispose()

# square opaque version for store upload
$sideBmp = New-Object System.Drawing.Bitmap($N, $N, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
$sg2 = [System.Drawing.Graphics]::FromImage($sideBmp)
$sg2.Clear([System.Drawing.Color]::FromArgb(255, 9, 20, 38))
$sg2.CompositingQuality = [System.Drawing.Drawing2D.CompositingQuality]::HighQuality
$sg2.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
$prevImg = [System.Drawing.Image]::FromFile("$outDir\icon_preview.png")
$sg2.DrawImage($prevImg, 0, 0, $N, $N)
$sg2.Dispose()
$sideBmp.Save("$outDir\app_icon_1024_square.png", [System.Drawing.Imaging.ImageFormat]::Png)
$sideBmp.Dispose()
$prevImg.Dispose()

Write-Host "DONE"
