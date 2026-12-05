param([switch]$Check)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$repository = Split-Path $PSScriptRoot -Parent
$textureRoot = Join-Path $repository 'src/main/resources/assets/runic_gods/textures'
$provenancePath = Join-Path $textureRoot 'asset_provenance.json'
$provenance = Get-Content -LiteralPath $provenancePath -Raw | ConvertFrom-Json
$manifestPath = Join-Path $textureRoot 'dev_art_manifest.json'
$manifest = Get-Content -LiteralPath $manifestPath -Raw | ConvertFrom-Json
# Selective pixel touch-ups for small-size recognition, applied after conversion (tools/weapon_touchups.py applies the same file).
$touchupsPath = Join-Path $repository 'art/weapons/touchups.json'
$touchups = if (Test-Path -LiteralPath $touchupsPath) { (Get-Content -LiteralPath $touchupsPath -Raw | ConvertFrom-Json).sprites } else { $null }
foreach ($entry in $provenance.assets.PSObject.Properties) {
    # Weapon sprites use Minecraft's native item resolution, including use states.
    $isWeapon = $entry.Name.StartsWith('item/')
    $size = if ($isWeapon) { 16 } else { 64 }
    $sourcePath = Join-Path $repository $entry.Value.source
    $destinationPath = Join-Path $textureRoot $entry.Name
    $sourceHash = (Get-FileHash -LiteralPath $sourcePath -Algorithm SHA256).Hash.ToLowerInvariant()
    if ($sourceHash -ne $entry.Value.source_sha256) { throw "Source hash differs: $sourcePath" }
    if ($Check) {
        $actual = (Get-FileHash -LiteralPath $destinationPath -Algorithm SHA256).Hash.ToLowerInvariant()
        if ($actual -ne $entry.Value.sha256) { throw "Texture hash differs: $destinationPath" }
        $texture = [System.Drawing.Bitmap]::FromFile($destinationPath)
        try {
            if ($texture.Width -ne $size -or $texture.Height -ne $size -or
                $entry.Value.size[0] -ne $size -or $entry.Value.size[1] -ne $size) {
                throw "Texture and provenance must be ${size}x${size}: $destinationPath"
            }
        } finally { $texture.Dispose() }
        continue
    }
    # Mechanical size conversion only. All artwork and alpha are authored by ImageGen.
    $source = [System.Drawing.Bitmap]::FromFile($sourcePath)
    try {
        $opaque = $entry.Value.PSObject.Properties.Name -contains 'opaque' -and $entry.Value.opaque
        if (-not $opaque -and ($source.PixelFormat -band [System.Drawing.Imaging.PixelFormat]::Alpha) -eq 0) {
            throw "ImageGen source has no alpha channel: $sourcePath"
        }
        $output = [System.Drawing.Bitmap]::new($size,$size,[System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
        try {
            $graphics = [System.Drawing.Graphics]::FromImage($output)
            try {
                $graphics.CompositingMode = [System.Drawing.Drawing2D.CompositingMode]::SourceCopy
                $graphics.InterpolationMode = if ($isWeapon) { [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic } else { [System.Drawing.Drawing2D.InterpolationMode]::NearestNeighbor }
                $graphics.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::Half
                $graphics.Clear([System.Drawing.Color]::Transparent)
                # Stable icon margins; block-face/cross textures fill their original UV plane.
                $padding = if ($isWeapon) { 1 } else { 0 }
                $graphics.DrawImage($source,[System.Drawing.Rectangle]::new($padding,$padding,$size-2*$padding,$size-2*$padding),0,0,$source.Width,$source.Height,[System.Drawing.GraphicsUnit]::Pixel)
            } finally { $graphics.Dispose() }
            if ($isWeapon) {
                # Coverage filtering retains thin shafts/strings at 16px; quantize alpha
                # to Minecraft item-style cutouts instead of leaving blurred fringes.
                for ($y = 0; $y -lt $size; $y++) {
                    for ($x = 0; $x -lt $size; $x++) {
                        $pixel = $output.GetPixel($x, $y)
                        $alpha = if ($pixel.A -ge 64) { 255 } else { 0 }
                        $output.SetPixel($x, $y, [System.Drawing.Color]::FromArgb($alpha, $pixel.R, $pixel.G, $pixel.B))
                    }
                }
            }
            if ($touchups -and ($touchups.PSObject.Properties.Name -contains $entry.Name)) {
                foreach ($pixel in $touchups.($entry.Name).pixels) {
                    $colour = [System.Drawing.ColorTranslator]::FromHtml([string]$pixel[2])
                    $output.SetPixel([int]$pixel[0], [int]$pixel[1], [System.Drawing.Color]::FromArgb(255, $colour.R, $colour.G, $colour.B))
                }
            }
            $output.Save($destinationPath,[System.Drawing.Imaging.ImageFormat]::Png)
        } finally { $output.Dispose() }
    } finally { $source.Dispose() }
    $entry.Value.size = @($size, $size)
    if ($isWeapon) {
        $entry.Value.provenance = 'Original ImageGen artwork; bicubic size conversion to 16x16, one-pixel margin, alpha coverage threshold 64/255'
        if ($touchups -and ($touchups.PSObject.Properties.Name -contains $entry.Name)) {
            $entry.Value.provenance += '; selective pixel touch-ups from art/weapons/touchups.json'
        }
    }
    $entry.Value.sha256 = (Get-FileHash -LiteralPath $destinationPath -Algorithm SHA256).Hash.ToLowerInvariant()
    $sha1 = (Get-FileHash -LiteralPath $destinationPath -Algorithm SHA1).Hash.ToLowerInvariant()
    $manifest.files | Add-Member -NotePropertyName $entry.Name -NotePropertyValue $sha1 -Force
}
if (-not $Check) {
    $manifest.generator = 'gen_dev_art.py + import_weapon_art.ps1 (see asset_provenance.json)'
    $manifest.version = 2
    $manifest | ConvertTo-Json -Depth 12 | Set-Content -LiteralPath $manifestPath
    $provenance | ConvertTo-Json -Depth 12 | Set-Content -LiteralPath $provenancePath
}
Write-Output "Verified $($provenance.assets.PSObject.Properties.Name.Count) original textures and sources"

