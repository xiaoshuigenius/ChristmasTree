Add-Type -AssemblyName System.Drawing
$img = [System.Drawing.Image]::FromFile('C:\pico\ChristmasTree\app\src\main\res\drawable\christmas_icon.jpg')
$cropHeight = $img.Height - 100
$crop = New-Object System.Drawing.Rectangle(0, 0, $img.Width, $cropHeight)
$bitmap = New-Object System.Drawing.Bitmap($crop.Width, $crop.Height)
$graphics = [System.Drawing.Graphics]::FromImage($bitmap)
$graphics.DrawImage($img, (New-Object System.Drawing.Rectangle(0, 0, $crop.Width, $crop.Height)), $crop, [System.Drawing.GraphicsUnit]::Pixel)
$resized = New-Object System.Drawing.Bitmap(1024, 1024)
$g2 = [System.Drawing.Graphics]::FromImage($resized)
$g2.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
$g2.DrawImage($bitmap, 0, 0, 1024, 1024)
$resized.Save('C:\pico\ChristmasTree\app\src\main\res\drawable\christmas_icon_1024.png', [System.Drawing.Imaging.ImageFormat]::Png)
$graphics.Dispose()
$g2.Dispose()
$img.Dispose()
$bitmap.Dispose()
$resized.Dispose()
Write-Host "Icon saved to christmas_icon_1024.png"
