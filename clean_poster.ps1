Add-Type -AssemblyName System.Drawing
$img = [System.Drawing.Image]::FromFile('C:\pico\ChristmasTree\docs\shots\christmas_poster.jpg')
$cropHeight = $img.Height - 60
$crop = New-Object System.Drawing.Rectangle(0, 0, $img.Width, $cropHeight)
$bitmap = New-Object System.Drawing.Bitmap($crop.Width, $crop.Height)
$graphics = [System.Drawing.Graphics]::FromImage($bitmap)
$graphics.DrawImage($img, (New-Object System.Drawing.Rectangle(0, 0, $crop.Width, $crop.Height)), $crop, [System.Drawing.GraphicsUnit]::Pixel)
$bitmap.Save('C:\pico\ChristmasTree\docs\shots\christmas_poster_clean.jpg', [System.Drawing.Imaging.ImageFormat]::Jpeg)
$graphics.Dispose()
$img.Dispose()
$bitmap.Dispose()
Write-Host "Poster cleaned"
