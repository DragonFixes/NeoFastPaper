#Requires -Version 5.1

<#
.SYNOPSIS
    Publishes the NeoFastPaper server jar to api.drak.gg.

.DESCRIPTION
    Uploads the newest deploy\neofastpaper-*-server.jar as the next build of
    project neofastpaper, through publish-jar.ps1. Servers running the
    NeoFastPaper loader pick it up on their next start.

    -Build runs .\gradlew.bat :neoforge:youerJar first (which copies the jar to
    deploy\) and labels the build with HEAD. Without -Build the commit comes from
    the jar name, which is the commit HEAD was on when Gradle configured and can
    be older than the code in the jar; pass -Commit to set it yourself.

    The token comes from DRAKGG_API_TOKEN and is never printed.

.PARAMETER Build
    Build the server jar with :neoforge:youerJar before publishing.

.PARAMETER Jar
    The jar to upload. Default: the newest neofastpaper-*-server.jar in deploy\.

.PARAMETER McVersion
    Minecraft version. Default: minecraft_version in gradle.properties.

.PARAMETER Channel
    Release channel: stable (default), beta or experimental.

.PARAMETER Commit
    Git commit the jar was built from. Default: HEAD with -Build, else the hash in the jar name.

.PARAMETER Changes
    One-line summary shown in the loader's startup report. Default: that commit's subject.

.PARAMETER DryRun
    Show what would be uploaded without uploading.

.PARAMETER Force
    Skip the confirmation prompt.

.EXAMPLE
    PS> .\scripts\publish-server.ps1 -DryRun
    Shows the jar, SHA-256 and fields that would be sent.

.EXAMPLE
    PS> .\scripts\publish-server.ps1 -Build -Force
    Builds the server jar, then publishes it as the next stable build.

.EXAMPLE
    PS> .\scripts\publish-server.ps1 -Channel beta -Changes "Async pathfinding preview"
    Publishes the newest jar as a beta build.
#>
[CmdletBinding()]
param(
    [switch]$Build,
    [string]$Jar,
    [string]$McVersion,
    [string]$Channel = 'stable',
    [string]$Commit,
    [string]$Changes,
    [switch]$DryRun,
    [switch]$Force
)

$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path

if ($Build) {
    if ($DryRun) {
        Write-Host 'Dry run: would run .\gradlew.bat :neoforge:youerJar first.'
    } else {
        Push-Location $root
        try {
            & (Join-Path $root 'gradlew.bat') ':neoforge:youerJar'
            $code = $LASTEXITCODE
        } finally {
            Pop-Location
        }
        if ($code) { Write-Host "publish-server: youerJar failed (exit $code)." -ForegroundColor Red; exit $code }
    }
    # The jar was just built from the working tree, so HEAD is the commit it holds.
    if (-not $Commit) { $Commit = (git -C $root rev-parse HEAD).Trim() }
}

$forward = @{ Project = 'neofastpaper'; Channel = $Channel }
if ($Jar) { $forward.Jar = $Jar }
if ($McVersion) { $forward.McVersion = $McVersion }
if ($Commit) { $forward.Commit = $Commit }
if ($Changes) { $forward.Changes = $Changes }
if ($DryRun) { $forward.DryRun = $true }
if ($Force) { $forward.Force = $true }

& (Join-Path $PSScriptRoot 'publish-jar.ps1') @forward
exit $LASTEXITCODE
