param(
    [string]$OutputParent = 'D:/NexLingo-runs',
    [string]$Jdk = 'C:/Program Files/Java/jdk-21',
    [string]$Maven = 'C:/Program Files/Apache/Maven/apache-maven-3.9.11/bin/mvn.cmd'
)

$ErrorActionPreference = 'Stop'
$backend = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '../../../..')).Path
$revision = 'ae35c4ce89b3d952ab7fbc22ea9caec899af30ec'
$reproduce = Join-Path $backend 'docs/thesis/experiments/reproduce'
if (!(Test-Path -LiteralPath (Join-Path $Jdk 'bin/java.exe'))) { throw "JDK missing: $Jdk" }
if (!(Test-Path -LiteralPath $Maven)) { throw "Maven missing: $Maven" }
& git -C $backend cat-file -e "$revision^{commit}"
if ($LASTEXITCODE -ne 0) { throw 'Archived experiment commit is unavailable.' }
$runId = (Get-Date -Format 'yyyyMMdd-HHmmss') + '-' + [guid]::NewGuid().ToString('N').Substring(0,6)
$runDir = [IO.Path]::GetFullPath((Join-Path $OutputParent "numeric-$runId"))
$backendPrefix = $backend.TrimEnd('\','/') + [IO.Path]::DirectorySeparatorChar
if ($runDir.StartsWith($backendPrefix, [StringComparison]::OrdinalIgnoreCase)) { throw 'Choose output outside Backend.' }
$null = New-Item -ItemType Directory -Path $runDir
$source = Join-Path $runDir 'source'
$raw = Join-Path $runDir 'raw'
$null = New-Item -ItemType Directory -Path $raw
$archive = Join-Path $runDir 'source.zip'
$oldJava = $env:JAVA_HOME
$timer = [Diagnostics.Stopwatch]::StartNew()
try {
    & git -C $backend archive --format=zip -o $archive $revision src pom.xml config
    if ($LASTEXITCODE -ne 0) { throw 'git archive failed.' }
    Expand-Archive -LiteralPath $archive -DestinationPath $source
    $hashes = @()
    foreach ($name in 'AdaptiveBenchTest','ChangeBenchTest','WeeklyAndMemoryTest') {
        $fixture = Join-Path $reproduce "$name.java"
        Copy-Item -LiteralPath $fixture -Destination (Join-Path $source "src/test/java/$name.java")
        $hashes += [pscustomobject]@{ File = "$name.java"; SHA256 = (Get-FileHash -LiteralPath $fixture -Algorithm SHA256).Hash }
    }
    $hashes | Export-Csv -LiteralPath (Join-Path $runDir 'inputs.csv') -NoTypeInformation -Encoding UTF8
    $env:JAVA_HOME = $Jdk
    Write-Host "Source commit: $revision"
    Write-Host "Result directory: $runDir"
    Push-Location -LiteralPath $source
    try {
        & $Maven '-B' '-Dcheckstyle.skip=true' '-Dtest=AdaptiveBenchTest,ChangeBenchTest,WeeklyAndMemoryTest' "-Dbench.out=$raw" test 2>&1 |
            Tee-Object -FilePath (Join-Path $runDir 'execution.txt')
        $mavenExit = $LASTEXITCODE
    } finally { Pop-Location }
    if ($mavenExit -ne 0) { throw "Maven failed with exit $mavenExit. See execution.txt." }
    $expected = 'cat','prediction','tuning','fsrs-events','fsrs-final','ahp','planning','performance-change','weekly','fsrs-budget','fsrs-probes'
    foreach ($name in $expected) {
        $file = Join-Path $raw "$name.csv"
        if (!(Test-Path -LiteralPath $file)) { throw "Missing output: $name.csv" }
    }
    $timer.Stop()
    [pscustomobject]@{
        SourceCommit = $revision
        CompletedAt = [DateTimeOffset]::Now.ToString('o')
        DurationSeconds = $timer.Elapsed.TotalSeconds
        MavenExit = $mavenExit
        CsvFiles = $expected.Count
        Dataset = 'Synthetic fixtures; direct application algorithms; mocked content repositories for roadmap'
    } | ConvertTo-Json | Set-Content -LiteralPath (Join-Path $runDir 'run.json') -Encoding UTF8
    Write-Host "Completed in $([math]::Round($timer.Elapsed.TotalSeconds,1)) seconds. CSV: $raw"
    Write-Host 'JUnit XML: source/target/surefire-reports'
} finally {
    $env:JAVA_HOME = $oldJava
}
