param(
    [string]$JavaHome=$env:JAVA_HOME,
    [string]$RuntimeHome,
    [string]$NodePath=(Get-Command node.exe -ErrorAction Stop).Source,
    [string]$Version='2.2.1'
)
$ErrorActionPreference='Stop'
$projectRoot=[IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$artifactRoot=Join-Path $projectRoot 'artifacts'
$payload=Join-Path $artifactRoot ('payload-'+$Version)
if(Test-Path -LiteralPath $payload){throw "Payload directory already exists: $payload. Use a fresh build directory."}
$jar=Join-Path $projectRoot ('build\libs\get_jobs-'+$Version+'.jar')
$driver=Join-Path $projectRoot 'build\patchright-driver\package'
if(-not(Test-Path -LiteralPath $jar)){throw 'Build bootJar first.'}
if(-not(Test-Path (Join-Path $driver 'cli.js'))){throw 'Run installPatchrightDriver first.'}
if($RuntimeHome) {
    if(-not(Test-Path (Join-Path $RuntimeHome 'bin\java.exe'))){throw 'RuntimeHome must contain a Windows Java 21 runtime.'}
} elseif(-not(Test-Path (Join-Path $JavaHome 'jmods'))){throw 'Use a full JDK 21 with jmods, or supply -RuntimeHome with a standalone Java 21 runtime.'}
New-Item -ItemType Directory -Path $payload -Force | Out-Null
Copy-Item -LiteralPath $jar -Destination (Join-Path $payload 'app.jar')
if($RuntimeHome) {Copy-Item -LiteralPath $RuntimeHome -Destination (Join-Path $payload 'runtime') -Recurse}
else {
    $jlink=Join-Path $JavaHome 'bin\jlink.exe'
    & $jlink --add-modules 'java.se,jdk.crypto.ec,jdk.unsupported,jdk.zipfs,jdk.charsets,jdk.localedata,jdk.management,jdk.naming.dns' --strip-debug --no-header-files --no-man-pages --output (Join-Path $payload 'runtime')
    if($LASTEXITCODE -ne 0){throw 'jlink failed'}
}
New-Item -ItemType Directory -Path (Join-Path $payload 'node') -Force | Out-Null
Copy-Item -LiteralPath $NodePath -Destination (Join-Path $payload 'node\node.exe')
$nodeLicense=Join-Path ([IO.Path]::GetDirectoryName($NodePath)) 'LICENSE'
if(-not(Test-Path -LiteralPath $nodeLicense)){throw 'Place the matching Node distribution LICENSE next to node.exe.'}
Copy-Item -LiteralPath $nodeLicense -Destination (Join-Path $payload 'node\LICENSE')
New-Item -ItemType Directory -Path (Join-Path $payload 'patchright-driver') -Force | Out-Null
Copy-Item -LiteralPath $driver -Destination (Join-Path $payload 'patchright-driver\package') -Recurse
Copy-Item -LiteralPath (Join-Path $projectRoot 'LICENSE'),(Join-Path $projectRoot 'THIRD_PARTY_NOTICES.md') -Destination $payload
# 内容清单只来自本轮新建的运行包，永远不从用户工作目录递归打包。
$entries=Get-ChildItem -LiteralPath $payload -Recurse -File | ForEach-Object {
    $relative=$_.FullName.Substring($payload.Length+1).Replace('\','/')
    if($relative -match '(^|/)(db|browser-data|cookies|logs|resume|\.local-runtime)(/|$)' -or $relative -match '\.(db|sqlite|har|netlog|docx|pdf|log)$'){throw "Private file in payload: $relative"}
    [pscustomobject]@{path=$relative;sha256=(Get-FileHash -LiteralPath $_.FullName -Algorithm SHA256).Hash.ToLowerInvariant();bytes=$_.Length}
}
@{version=$Version;files=@($entries)} | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $payload 'manifest.json') -Encoding UTF8
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip=Join-Path $artifactRoot ('payload-'+$Version+'.zip')
[IO.Compression.ZipFile]::CreateFromDirectory($payload,$zip,[IO.Compression.CompressionLevel]::Optimal,$false)
$release=Join-Path $projectRoot 'release';New-Item -ItemType Directory -Path $release -Force | Out-Null
$exe=Join-Path $release ('BossJobAssistant-'+$Version+'-win-x64.exe')
$compiler=Join-Path $env:WINDIR 'Microsoft.NET\Framework64\v4.0.30319\csc.exe'
$sources=Get-ChildItem -LiteralPath (Join-Path $projectRoot 'launcher') -Filter '*.cs' | ForEach-Object FullName
& $compiler /nologo /target:winexe /optimize+ /reference:System.Windows.Forms.dll /reference:System.Drawing.dll /reference:System.Web.Extensions.dll /reference:System.IO.Compression.dll /reference:System.IO.Compression.FileSystem.dll ('/resource:'+ $zip+',BossPayload.zip') ('/out:'+$exe) @sources
if($LASTEXITCODE -ne 0){throw 'Launcher compilation failed'}
$hash=(Get-FileHash -LiteralPath $exe -Algorithm SHA256).Hash.ToLowerInvariant()
"$hash  $([IO.Path]::GetFileName($exe))" | Set-Content -LiteralPath ($exe+'.sha256') -Encoding ASCII
Write-Output "Built $exe"
