# SPDX-License-Identifier: GPL-3.0-or-later
# For PcMakesCutscenesTest: the program's own window, off the screen. It opens the page Cutscenes, picks the game, and says what its button
# offers; with CODE it types that and the address, presses the button, and says how it ended.
param($exe, $data, $game, $address, $code)
Add-Type -AssemblyName System.Windows.Forms, System.Drawing
$a = [Reflection.Assembly]::LoadFile($exe)
$f = [Reflection.BindingFlags]'Instance,Static,NonPublic,Public'
$t = $a.GetType('ModSender.Window')
$w = [Activator]::CreateInstance($t, $f, $null, @([string]$data), $null)
function Field($name) { $t.GetField($name, $f).GetValue($w) }
function Wait($what) {
    $end = (Get-Date).AddSeconds(20)
    while (-not (& $what)) {
        [Windows.Forms.Application]::DoEvents()
        Start-Sleep -Milliseconds 20
        if ((Get-Date) -gt $end) { "not: $what"; exit 1 }
    }
}
$t.GetField('looking', $f).SetValue($w, $true) # (it looks for no handheld)
$t.GetField('game', $f).SetValue($w, $game)
$w.StartPosition = 'Manual'; $w.Location = New-Object Drawing.Point -5000, -5000; $w.ShowInTaskbar = $false
$w.Show()
(Field 'ofCutscenes').PerformClick()
Wait { (Field 'send').Text -eq 'Start' }
$later = (Get-Date).AddSeconds(1); Wait { (Get-Date) -gt $later } # (what it does by itself has its time)
"offers $((Field 'send').Text). $((Field 'wants').Text)"
if ($code) {
    (Field 'code').Text = $code; (Field 'address').Text = $address
    (Field 'send').PerformClick()
    Wait { (Field 'transfer') -eq $null }
    "$((Field 'status').Text) $((Field 'detail').Text)"
}
$w.Dispose()
