param([Parameter(Mandatory)][string]$Package)
$ErrorActionPreference = 'Stop'
$dexdump = Join-Path $env:ANDROID_HOME 'build-tools/37.0.0/dexdump'
$archive = [IO.Compression.ZipFile]::OpenRead((Resolve-Path $Package))
$file = [IO.Path]::GetTempFileName()
try {
    foreach ($entry in $archive.Entries) {
        if ($entry.FullName -notmatch '^(base/dex/)?classes\d*\.dex$') { continue }
        [IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $file, $true)
        # Limit output to the generated class. Room calls its constructor by reflection.
        $methods = & $dexdump $file | Select-String 'in Landroidx/work/impl/WorkDatabase_Impl;' -Context 0,3
        if ($LASTEXITCODE -ne 0) { throw "dexdump failed for $Package" }
        foreach ($method in $methods) {
            $signature = $method.Context.PostContext -join ' '
            if ($signature -match "name\s+: '<init>'\s+type\s+: '\(\)V'\s+access\s+: .*PUBLIC CONSTRUCTOR") {
                return
            }
        }
    }
    throw "$Package is missing the public WorkDatabase_Impl() constructor required by Room"
} finally {
    $archive.Dispose()
    [IO.File]::Delete($file)
}
