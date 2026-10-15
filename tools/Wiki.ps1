param([Parameter(ValueFromRemainingArguments = $true)][string[]]$WikiArguments)
$ErrorActionPreference = 'Stop'
$wikiPython = Join-Path $env:USERPROFILE '.cache\codex-runtimes\codex-primary-runtime\dependencies\python\python.exe'
if (-not (Test-Path -LiteralPath $wikiPython)) {
    $wikiPython = (Get-Command python -ErrorAction Stop).Source
}
& $wikiPython (Join-Path $PSScriptRoot 'wiki_knowledge.py') @WikiArguments
exit $LASTEXITCODE
