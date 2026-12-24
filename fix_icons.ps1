Add-Type -AssemblyName System.Drawing

$sourcePath = 'C:\pico\ChristmasTree\app\src\main\res\drawable\christmas_icon_1024.png'
$sourceImage = [System.Drawing.Image]::FromFile($sourcePath)

$densities = @{
    'mipmap-mdpi' = 48
    'mipmap-hdpi' = 72
    'mipmap-xhdpi' = 96
    'mipmap-xxhdpi' = 144
    'mipmap-xxxhdpi' = 192
}

foreach ($density in $densities.GetEnumerator()) {
    $dir = "C:\pico\ChristmasTree\app\src\main\res\$($density.Key)"
    if (!(Test-Path $dir)) {
        New-Item -ItemType Directory -Path $dir -Force | Out-Null
    }
    
    $size = $density.Value
    $bitmap = New-Object System.Drawing.Bitmap($size, $size)
    $graphics = [System.Drawing.Graphics]::FromImage($bitmap)
    $graphics.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
    $graphics.DrawImage($sourceImage, 0, 0, $size, $size)
    
    $outputPath = "$dir\ic_spatial_launcher.png"
    $bitmap.Save($outputPath, [System.Drawing.Imaging.ImageFormat]::Png)
    
    $graphics.Dispose()
    $bitmap.Dispose()
    
    Write-Host "Created $outputPath ($size x $size)"
}

$sourceImage.Dispose()
Write-Host "All mipmap icons created"
