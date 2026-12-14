# Spielt das Vertragspaket de.sdlc:sdlc-contracts als vendored Artefakt in
# backend/libs/maven-repo ein. Noetig nach jeder Versionsaenderung in backend/pom.xml.
#
# Nutzung:
#   .\scripts\vendor-contracts.ps1 -Version 2.2.0
#   .\scripts\vendor-contracts.ps1 -Version 2.2.0 -SourceDir C:\Develop\SDLC\sdlc-contracts
#
# -SourceDir nutzt einen vorhandenen Clone, ohne ihn anzufassen: der Tag wird per
# git archive in ein temporaeres Verzeichnis entpackt. Ohne -SourceDir wird der
# Tag frisch geklont (dafuer braucht dieser Rechner Zugang zum privaten Repo).
param(
    [Parameter(Mandatory = $true)][string]$Version,
    [string]$Remote = 'https://github.com/Arnold1307/sdlc-contracts.git',
    [string]$SourceDir
)

$ErrorActionPreference = 'Stop'
$repoRoot = Split-Path -Parent $PSScriptRoot
$tag = 'v' + $Version
$work = Join-Path $env:TEMP ('vendor-contracts-' + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Force -Path $work | Out-Null

try {
    if ($SourceDir) {
        $tarFile = Join-Path $work ($tag + '.tar')
        git -C $SourceDir archive --format=tar -o $tarFile $tag
        if ($LASTEXITCODE -ne 0) { throw "git archive $tag in $SourceDir fehlgeschlagen." }
        tar -xf $tarFile -C $work
        if ($LASTEXITCODE -ne 0) { throw "Entpacken von $tarFile fehlgeschlagen." }
    } else {
        git clone --quiet --depth 1 --branch $tag $Remote (Join-Path $work 'src')
        if ($LASTEXITCODE -ne 0) { throw "Clone von $Remote@$tag fehlgeschlagen (Zugang noetig, oder -SourceDir nutzen)." }
    }

    $contractsRoot = if ($SourceDir) { $work } else { Join-Path $work 'src' }
    $pomPath = Join-Path $contractsRoot 'java\pom.xml'
    if (-not (Test-Path -LiteralPath $pomPath)) { throw "Pom nicht gefunden: $pomPath" }

    mvn -B -q -f $pomPath package -DskipTests
    if ($LASTEXITCODE -ne 0) { throw "Build von sdlc-contracts $Version fehlgeschlagen." }

    $builtJar = Join-Path $contractsRoot ("java\target\sdlc-contracts-" + $Version + '.jar')
    if (-not (Test-Path -LiteralPath $builtJar)) { throw "Erwartetes Jar fehlt: $builtJar" }

    $target = Join-Path $repoRoot ('backend\libs\maven-repo\de\sdlc\sdlc-contracts\' + $Version)
    New-Item -ItemType Directory -Force -Path $target | Out-Null
    $jarName = 'sdlc-contracts-' + $Version + '.jar'
    Copy-Item -LiteralPath $builtJar -Destination (Join-Path $target $jarName) -Force
    Copy-Item -LiteralPath $pomPath -Destination (Join-Path $target ('sdlc-contracts-' + $Version + '.pom')) -Force

    foreach ($name in $jarName, ('sdlc-contracts-' + $Version + '.pom')) {
        $file = Join-Path $target $name
        $sha1 = (Get-FileHash -LiteralPath $file -Algorithm SHA1).Hash.ToLowerInvariant()
        Set-Content -LiteralPath ($file + '.sha1') -Value $sha1 -NoNewline -Encoding ascii
        Write-Host ($name + '  sha1=' + $sha1 + '  sha256=' + (Get-FileHash -LiteralPath $file -Algorithm SHA256).Hash.ToLowerInvariant())
    }

    # Nur die gepinnte Version im Repo lassen, damit keine Altlasten mitgeschleppt werden.
    $versionsRoot = Split-Path -Parent $target
    Get-ChildItem -LiteralPath $versionsRoot -Directory |
        Where-Object { $_.FullName -ne $target } |
        ForEach-Object {
            Write-Host ('Entferne alte Version: ' + $_.Name)
            Remove-Item -LiteralPath $_.FullName -Recurse -Force
        }

    $pinnedMatch = Select-String -LiteralPath (Join-Path $repoRoot 'backend\pom.xml') -Pattern '<artifactId>sdlc-contracts</artifactId>' -Context 0,1 |
        Select-Object -First 1
    $pinnedLine = if ($pinnedMatch) { $pinnedMatch.Line + ' ' + ($pinnedMatch.Context.PostContext -join ' ') } else { '' }
    if ($pinnedLine -notmatch ('<version>' + [regex]::Escape($Version) + '</version>')) {
        Write-Warning 'backend/pom.xml pinnt eine andere Version als das gerade eingespielte Artefakt.'
    }

    Write-Host ('Vendored: ' + $target)
} finally {
    Remove-Item -LiteralPath $work -Recurse -Force -ErrorAction SilentlyContinue
}
