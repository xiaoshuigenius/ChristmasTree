$ErrorActionPreference = 'Continue'
Add-Type -AssemblyName System.Drawing

$log = @()

# 1) PathGradientBrush 测试
try {
    $p = New-Object System.Drawing.Drawing2D.GraphicsPath
    $p.AddEllipse(0, 0, 100, 100)
    $br = New-Object System.Drawing.Drawing2D.PathGradientBrush($p)
    $br.CenterColor = [System.Drawing.Color]::FromArgb(200, 255, 0, 0)
    $br.SurroundColors = [System.Drawing.Color[]]@([System.Drawing.Color]::FromArgb(0, 255, 0, 0))
    $log += "PathGradientBrush: OK, PointCount=$($p.PointCount)"
} catch {
    $log += "PathGradientBrush FAIL: $($_.Exception.Message)"
}

# 2) LinearGradientBrush 测试（RectangleF）
try {
    $rf = [System.Drawing.RectangleF]::new(0, 0, 100, 100)
    $lg = New-Object System.Drawing.Drawing2D.LinearGradientBrush($rf, [System.Drawing.Color]::Blue, [System.Drawing.Color]::Red, [System.Drawing.Drawing2D.LinearGradientMode]::Vertical)
    $log += "LinearGradientBrush(RectF): OK"
} catch {
    $log += "LinearGradientBrush(RectF) FAIL: $($_.Exception.Message)"
}

# 3) SolidBrush with nested static call
try {
    $sb = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(255, 1, 2, 3))
    $log += "SolidBrush: OK"
} catch {
    $log += "SolidBrush FAIL: $($_.Exception.Message)"
}

# 4) Bitmap ctor
try {
    $b = New-Object System.Drawing.Bitmap(64, 64, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    $log += "Bitmap: OK"
} catch {
    $log += "Bitmap FAIL: $($_.Exception.Message)"
}

# 5) 函数返回数组
function New-Surface {
    $bmp = New-Object System.Drawing.Bitmap(64, 64, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    return , @($bmp, $g)
}
$pair = New-Surface
$log += "Surface pair: count=$($pair.Count) type0=$($pair[0].GetType().Name)"

$log | ForEach-Object { Write-Host $_ }
