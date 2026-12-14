# Starts the local demo. Finds a JDK 21+ if JAVA_HOME is not already one.
Set-Location $PSScriptRoot
function Test-Jdk($path) {
    if (-not $path -or -not (Test-Path "$path\release")) { return $false }
    $line = Select-String -Path "$path\release" -Pattern '^JAVA_VERSION="(\d+)' | Select-Object -First 1
    return $line -and [int]$line.Matches[0].Groups[1].Value -ge 21
}
if (-not (Test-Jdk $env:JAVA_HOME)) {
    $found = Get-ChildItem "$HOME\.jdks", "C:\Program Files\Java", "C:\Program Files\Eclipse Adoptium" -Directory -ErrorAction SilentlyContinue |
        Where-Object { Test-Jdk $_.FullName } | Select-Object -Last 1
    if (-not $found) { Write-Host "Install JDK 21 or newer first."; exit 1 }
    $env:JAVA_HOME = $found.FullName
}
Write-Host "Using JDK at $env:JAVA_HOME"
# A jar is used because "spring-boot:run" fails when the folder path has non-English letters.
.\mvnw.cmd -q -DskipTests package
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
& "$env:JAVA_HOME\bin\java.exe" -jar target\ghasla-go-1.0.0.jar
