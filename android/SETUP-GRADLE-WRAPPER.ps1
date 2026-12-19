# Booksty 3.3.5 - official Gradle 9.3.1 Wrapper setup
# Downloaded Wrapper JAR and Gradle distribution are verified with Gradle-published SHA256.
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
$root = $PSScriptRoot
$expectedJar = 'b3a875ddc1f044746e1b1a55f645584505f4a10438c1afea9f15e92a7c42ec13'
$expectedDist = 'b266d5ff6b90eada6dc3b20cb090e3731302e553a27c5d3e4df1f0d76beaff06'
$base = 'https://raw.githubusercontent.com/gradle/gradle/v9.3.1'
$jarTarget = Join-Path $root 'gradle/wrapper/gradle-wrapper.jar'
$winTarget = Join-Path $root 'gradlew.bat'
$unixTarget = Join-Path $root 'gradlew'
$props = Join-Path $root 'gradle/wrapper/gradle-wrapper.properties'
if (-not (Test-Path $props)) { throw 'Missing gradle-wrapper.properties; extract the ZIP first.' }
$stage = Join-Path $env:TEMP ('booksty-wrapper-' + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Force -Path $stage | Out-Null
try {
    $needJar = $true
    if (Test-Path $jarTarget) {
        $existingHash = (Get-FileHash $jarTarget -Algorithm SHA256).Hash.ToLowerInvariant()
        if ($existingHash -ne $expectedJar) { throw ('Unexpected gradle-wrapper.jar checksum: ' + $existingHash) }
        $needJar = $false
    }
    $downloads = @()
    if ($needJar) {
        $downloads += @{ Url = 'https://services.gradle.org/distributions/gradle-9.3.1-wrapper.jar'; File = 'gradle-wrapper.jar' }
    }
    if (-not (Test-Path $winTarget)) { $downloads += @{Url = ($base + '/gradlew.bat'); File = 'gradlew.bat'} }
    if (-not (Test-Path $unixTarget)) { $downloads += @{Url = ($base + '/gradlew'); File = 'gradlew'} }
    $client = New-Object System.Net.WebClient
    $client.Headers.Add('User-Agent','Booksty-Gradle-Wrapper')
    foreach ($item in $downloads) {
        $target = Join-Path $stage $item.File
        Write-Host ('Downloading official ' + $item.File + ' ...')
        try {
            $client.DownloadFile($item.Url, $target)
        } catch {
            if ($item.File -ne 'gradle-wrapper.jar') { throw }
            Write-Host 'Trying official Gradle GitHub source...' -ForegroundColor Yellow
            $client.DownloadFile(($base + '/gradle/wrapper/gradle-wrapper.jar'), $target)
        }
    }
    if ($needJar) {
        $actual = (Get-FileHash (Join-Path $stage 'gradle-wrapper.jar') -Algorithm SHA256).Hash.ToLowerInvariant()
        if ($actual -ne $expectedJar) { throw ('Unsafe Wrapper JAR SHA256: ' + $actual) }
        Copy-Item (Join-Path $stage 'gradle-wrapper.jar') $jarTarget -Force
    }
    if (-not (Test-Path $winTarget)) { Copy-Item (Join-Path $stage 'gradlew.bat') $winTarget -Force }
    if (-not (Test-Path $unixTarget)) { Copy-Item (Join-Path $stage 'gradlew') $unixTarget -Force }
    $contents = Get-Content $props -Raw
    if ($contents -notmatch '(?m)^distributionSha256Sum=') {
        Add-Content -Path $props -Value ('distributionSha256Sum=' + $expectedDist)
    } elseif ($contents -notmatch ('(?m)^distributionSha256Sum=' + $expectedDist + '\s*$')) {
        throw 'Gradle distribution checksum in gradle-wrapper.properties was changed unexpectedly.'
    }
    Write-Host 'OK: verified official Gradle 9.3.1 Wrapper files are in the project.' -ForegroundColor Green
} catch {
    Write-Error ('Gradle Wrapper setup failed: ' + $_.Exception.Message)
    exit 1
} finally {
    if (Test-Path $stage) { Remove-Item -Path $stage -Force -Recurse -ErrorAction SilentlyContinue }
}
