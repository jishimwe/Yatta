<#
.SYNOPSIS
    Tags HEAD as vX.Y.Z and (after confirmation) pushes the tag — triggering
    .github/workflows/release.yml, which derives versionCode/versionName from the tag itself.
    No longer bumps app/build.gradle.kts or commits anything: the tag is the sole source of
    truth for the release version.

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

# HEAD already tagged → a new release with no new commits. Still a real footgun even without a
# version-bump commit: it would release the same commit under two version numbers.
$headTags = git tag --points-at HEAD
if ($headTags) {
    Write-Error "HEAD is already tagged ($($headTags -join ', ')) — make a commit before cutting a new release."
    exit 1
}

# Reject a duplicate target tag up front.
if (git tag --list "v$Version") {
    Write-Error "Tag v$Version already exists. Pick a new version or delete the stale tag first."
    exit 1
}

# There's no commit step anymore, so HEAD must already BE origin/master — otherwise a tag-only
# push would succeed even for a stale/diverged local master, silently releasing a commit that was
# never actually the published tip.
git fetch origin master
$localHead = git rev-parse HEAD
$remoteHead = git rev-parse origin/master
if ($localHead -ne $remoteHead) {
    Write-Error "HEAD ($($localHead.Substring(0,7))) does not match origin/master ($($remoteHead.Substring(0,7))) — push your commits to master first, then re-run this script."
    exit 1
}

git tag "v$Version"

Write-Host ""
Write-Host "Tagged v$Version locally at $($localHead.Substring(0,7)). Push now to trigger release.yml? [y/N]"
$confirm = Read-Host
if ($confirm -ne "y" -and $confirm -ne "Y") {
    Write-Host "Not pushed. Run 'git push origin v$Version' yourself when ready."
    exit 0
}

git push origin "v$Version"
Write-Host "Pushed. Check the Actions tab for the release.yml run."
