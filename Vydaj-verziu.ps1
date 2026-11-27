# Vydanie novej verzie DNG Camera na GitHub.
# Pred spustenim: zvysit versionName v app/build.gradle.kts a v CHANGELOG.md mat sekciu "## [verzia]".
# Skript zostavi podpisanu release verziu s neutralnym ID, ulozi ju do dist\, a po potvrdeni
# vytvori v gite znacku vX.Y.Z a na GitHube Release s APK a textom z CHANGELOG.md.
# -IbaZostavit: iba zostavi APK, nic nezverejni.
param([switch]$IbaZostavit)

$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

function Stop-WithMessage($text) {
    Write-Host ""
    Write-Host $text -ForegroundColor Red
    exit 1
}

# 1. Verzia z app/build.gradle.kts
$gradle = Get-Content 'app/build.gradle.kts' -Raw
if ($gradle -notmatch 'versionName\s*=\s*"(\d+\.\d+\.\d+)"') { Stop-WithMessage 'V app/build.gradle.kts chyba versionName v tvare 1.2.3.' }
$version = $Matches[1]
$tag = "v$version"
# Verzie 0.x.y su beta: na GitHube sa oznacia ako pre-release a v nazve maju (beta)
$isBeta = $version.StartsWith('0.')
$title = if ($isBeta) { "DNG Camera $version (beta)" } else { "DNG Camera $version" }
Write-Host "Verzia: $version$(if ($isBeta) { ' (beta, pre-release)' })" -ForegroundColor Cyan

# 2. Text vydania z CHANGELOG.md (sekcia "## [verzia]" az po dalsiu "## ")
$changelog = Get-Content 'CHANGELOG.md' -Raw
$pattern = "(?ms)^## \[$([regex]::Escape($version))\][^\n]*\n(.*?)(?=^## |\z)"
$match = [regex]::Match($changelog, $pattern)
if (-not $match.Success -or [string]::IsNullOrWhiteSpace($match.Groups[1].Value)) {
    Stop-WithMessage "V CHANGELOG.md chyba sekcia '## [$version]' s popisom zmien."
}
$notes = $match.Groups[1].Value.Trim()

# 3. Kontroly pred zostavenim
if (-not (Test-Path 'keystore.env')) { Stop-WithMessage 'Chyba keystore.env: release verzia musi byt podpisana vlastnym klucom (my-upload-key.jks).' }
if (-not $IbaZostavit) {
    if (git status --porcelain) { Stop-WithMessage 'V gite su necommitnute zmeny. Najprv ich commitni.' }
    if (git tag --list $tag) { Stop-WithMessage "Znacka $tag uz existuje. Zvys versionName." }
}

# 4. Zostavenie podpisanej release verzie s neutralnym ID
& .\gradlew.bat assembleRelease -PneutralId
if ($LASTEXITCODE -ne 0) { Stop-WithMessage 'Zostavenie zlyhalo.' }
New-Item -ItemType Directory -Force 'dist' | Out-Null
$apk = "dist\dngcamera-$version.apk"
Copy-Item 'app\build\outputs\apk\release\app-release.apk' $apk -Force
$notesFile = "dist\notes-$version.md"
[IO.File]::WriteAllText((Join-Path $PSScriptRoot $notesFile), $notes, (New-Object Text.UTF8Encoding $false))

# Kontrola podpisu: odtlacok certifikatu musi byt pri kazdej verzii rovnaky
$apksigner = Get-ChildItem "$env:LOCALAPPDATA\Android\Sdk\build-tools\*\apksigner.bat" -ErrorAction SilentlyContinue | Sort-Object FullName | Select-Object -Last 1
if ($apksigner) {
    & $apksigner.FullName verify --print-certs $apk | Select-String 'SHA-256'
}
Write-Host ""
Write-Host "Hotove: $apk" -ForegroundColor Green
if ($IbaZostavit) { exit 0 }

# 5. Zverejnenie
if (-not (git remote)) { Stop-WithMessage 'Repozitar nema GitHub remote (git remote add origin ...). APK je pripravene v dist\.' }
if (-not (Get-Command gh -ErrorAction SilentlyContinue)) { Stop-WithMessage 'Chyba GitHub CLI (winget install GitHub.cli, potom gh auth login). APK je pripravene v dist\.' }
Write-Host ""
Write-Host "Text vydania:" -ForegroundColor Cyan
Write-Host $notes
Write-Host ""
$answer = Read-Host "Zverejnit $tag na GitHub? (a/n)"
if ($answer -ne 'a') { Write-Host 'Nic sa nezverejnilo.'; exit 0 }

git tag -a $tag -m "DNG Camera $version"
git push origin HEAD $tag
if ($LASTEXITCODE -ne 0) { Stop-WithMessage 'Push zlyhal.' }
$releaseArgs = @($tag, $apk, '--title', $title, '--notes-file', $notesFile)
if ($isBeta) { $releaseArgs += '--prerelease' }
gh release create @releaseArgs
if ($LASTEXITCODE -ne 0) { Stop-WithMessage 'Vytvorenie Release zlyhalo. Znacka je uz na GitHube, Release sa da dokoncit na webe.' }
Write-Host "Zverejnene: $tag" -ForegroundColor Green
