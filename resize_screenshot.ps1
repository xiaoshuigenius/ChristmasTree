Add-Type -AssemblyName System.Drawing
$img = [System.Drawing.Image]::FromFile('C:\pico\ChristmasTree\docs\shots\v33_pinch_snow.png')
$resized = New-Object System.Drawing.Bitmap(2560, 1440)
$g = [System.Drawing.Graphics]::FromImage($resized)
$g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
$g.DrawImage($img, 0, 0, 2560, 1440)
$resized.Save('C:\pico\ChristmasTree\docs\shots\screenshot_2560.jpg', [System.Drawing.Imaging.ImageFormat]::Jpeg)
$g.Dispose()
$img.Dispose()
$resized.Dispose()
Write-Host "Screenshot resized"
