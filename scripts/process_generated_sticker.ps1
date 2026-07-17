param(
    [Parameter(Mandatory = $true)]
    [string] $Source,

    [Parameter(Mandatory = $true)]
    [ValidatePattern('^[a-z0-9_]+$')]
    [string] $Name
)

$ErrorActionPreference = 'Stop'

$workspace = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$sourceCandidate = $Source
if (-not (Test-Path -LiteralPath $sourceCandidate)) {
    $pathMatches = [regex]::Matches($Source, '([A-Za-z]:\\[^\s]+\.png)')
    if ($pathMatches.Count -eq 0) {
        throw "Could not find a generated PNG path in the image output hint"
    }
    $sourceCandidate = $pathMatches[$pathMatches.Count - 1].Groups[1].Value
}
$sourcePath = (Resolve-Path -LiteralPath $sourceCandidate).Path
$generatedRoot = (Resolve-Path (Join-Path $env:USERPROFILE '.codex\generated_images')).Path
if (-not $sourcePath.StartsWith($generatedRoot, [System.StringComparison]::OrdinalIgnoreCase)) {
    throw "Generated image is outside the expected Codex image directory: $sourcePath"
}

$chromaDir = Join-Path $workspace 'artifacts\stickers\chroma'
$finalDir = Join-Path $workspace 'app\src\main\res\drawable-nodpi'
New-Item -ItemType Directory -Force -Path $chromaDir, $finalDir | Out-Null

$chromaPath = Join-Path $chromaDir "$Name.png"
$finalPath = Join-Path $finalDir "$Name.png"
Copy-Item -LiteralPath $sourcePath -Destination $chromaPath -Force

$remover = Join-Path $env:USERPROFILE '.codex\skills\.system\imagegen\scripts\remove_chroma_key.py'
& python $remover `
    --input $chromaPath `
    --out $finalPath `
    --auto-key border `
    --soft-matte `
    --transparent-threshold 12 `
    --opaque-threshold 220 `
    --despill `
    --force
if ($LASTEXITCODE -ne 0) {
    throw "Chroma-key removal failed for $Name"
}

$validation = @'
import sys
from pathlib import Path
from PIL import Image

path = Path(sys.argv[1])
image = Image.open(path)
if image.mode != "RGBA":
    raise SystemExit(f"{path.name}: expected RGBA, got {image.mode}")

alpha = image.getchannel("A")
minimum, maximum = alpha.getextrema()
pixels = alpha.histogram()
visible = 1.0 - pixels[0] / (image.width * image.height)
if minimum != 0 or maximum != 255:
    raise SystemExit(f"{path.name}: invalid alpha range {(minimum, maximum)}")
if not 0.08 <= visible <= 0.88:
    raise SystemExit(f"{path.name}: implausible visible coverage {visible:.3f}")

corners = [
    alpha.getpixel((0, 0)),
    alpha.getpixel((image.width - 1, 0)),
    alpha.getpixel((0, image.height - 1)),
    alpha.getpixel((image.width - 1, image.height - 1)),
]
if any(value != 0 for value in corners):
    raise SystemExit(f"{path.name}: non-transparent corner {corners}")

print(f"{path.name}: {image.width}x{image.height} RGBA visible={visible:.1%}")
'@
$validation | python - $finalPath
if ($LASTEXITCODE -ne 0) {
    throw "Transparency validation failed for $Name"
}
