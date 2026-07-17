<#
.SYNOPSIS
    Bumps the release version, commits, tags, and (after confirmation) pushes — triggering
    .github/workflows/release.yml.

.EXAMPLE
    .\release.ps1 1.0.1
#>
param(
    [Parameter(Mandatory = $true, Position = 0)]
    [string]$Version
)

$ErrorActionPreference = "Stop"

if ($Version -notmatch '^\d+\.\d+\.\d+$') {
    Write-Error "Version must look like 1.2.3 (got '$Version')."
    exit 1
}

Set-Location $PSScriptRoot

$status = git status --porcelain
if ($status) {
    Write-Error "Working tree isn't clean — commit or stash your other changes first, so they don't get swept into the version-bump commit:`n$status"
    exit 1
}

# HEAD already tagged → a new release with no new commits. Catch it before mutating the build file,
# so a stranded version-bump commit can't be left behind.
$headTags = git tag --points-at HEAD
if ($headTags) {
    Write-Error "HEAD is already tagged ($($headTags -join ', ')) — make a commit before cutting a new release."
    exit 1
}

# Reject a duplicate target tag up front — 'git tag' would fail later, after the bump was committed.
if (git tag --list "v$Version") {
    Write-Error "Tag v$Version already exists. Pick a new version or delete the stale tag first."
    exit 1
}

$buildFile = "app/build.gradle.kts"
$content = Get-Content $buildFile -Raw

if ($content -notmatch 'versionCode = (\d+)') {
    Write-Error "Couldn't find 'versionCode = N' in $buildFile."
    exit 1
}
$nextVersionCode = [int]$Matches[1] + 1

$content = $content -replace 'versionCode = \d+', "versionCode = $nextVersionCode"
$content = $content -replace 'versionName = "[^"]*"', "versionName = `"$Version`""
Set-Content -Path $buildFile -Value $content -NoNewline

Write-Host "Bumped versionName to $Version, versionCode to $nextVersionCode."

git add $buildFile
git commit -m "chore(build): bump version to v$Version (versionCode $nextVersionCode)"
git tag "v$Version"

Write-Host ""
Write-Host "Committed and tagged v$Version locally. Push now to trigger release.yml? [y/N]"
$confirm = Read-Host
if ($confirm -ne "y" -and $confirm -ne "Y") {
    Write-Host "Not pushed. Run 'git push origin master && git push origin v$Version' yourself when ready."
    exit 0
}

git push origin master
git push origin "v$Version"
Write-Host "Pushed. Check the Actions tab for the release.yml run."
