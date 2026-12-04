<#
.SYNOPSIS
  Refreshes config/item-prices.json, the Grand Exchange price snapshot the launcher hands to RuneLite.

.DESCRIPTION
  RuneLite 1.11.19 asks api.runelite.net for prices at /runelite-1.11.19/item/prices.js, and that
  address now returns 404 (RuneLite only serves the newest version's file). Without prices, the
  Ground Items plugin has no GE values and loot beams never show.

  This script downloads the current price list once, using the newest RuneLite version from
  static.runelite.net/bootstrap.json, and keeps only the fields 1.11.19 reads (id, name, price,
  wikiPrice). The launcher serves the file on 127.0.0.1, so no request leaves the player's PC.
  Run it again whenever you want fresher prices, then rebuild the client.
#>
[CmdletBinding()]
param(
    [string]$Out
)
$ErrorActionPreference = 'Stop'
# Windows PowerShell 5.1 leaves $PSScriptRoot empty while binding parameter defaults.
if (-not $Out) { $Out = Join-Path (Split-Path -Parent $MyInvocation.MyCommand.Path) 'config\item-prices.json' }

$bootstrap = Invoke-RestMethod -Uri 'https://static.runelite.net/bootstrap.json'
$version = $bootstrap.version
if (-not $version) { throw 'static.runelite.net/bootstrap.json has no version field.' }

$url = "https://api.runelite.net/runelite-$version/item/prices.js"
Write-Host "Downloading $url"
$prices = Invoke-RestMethod -Uri $url
if ($prices.Count -lt 1000) { throw "Only $($prices.Count) prices came back from $url, refusing to overwrite." }

# One entry per line, sorted by id, so a refresh shows up as a readable diff.
$lines = $prices | Sort-Object { [int]$_.id } | ForEach-Object {
    # 1.11.19 reads prices as int and Gson rejects the whole list on one overflow, so clamp.
    $price = [Math]::Min([long]$_.price, [long][int]::MaxValue)
    $wiki = [Math]::Min([long]$_.wikiPrice, [long][int]::MaxValue)
    $entry = [ordered]@{ id = [int]$_.id; name = [string]$_.name; price = $price; wikiPrice = $wiki }
    $entry | ConvertTo-Json -Compress
}
$json = "[`n" + ($lines -join ",`n") + "`n]`n"
[IO.File]::WriteAllText($Out, $json, (New-Object Text.UTF8Encoding $false))
Write-Host "Wrote $($prices.Count) prices to $Out (RuneLite $version)"
