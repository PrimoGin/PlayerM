# Cửa sổ nhỏ để thử kéo thả: nhấn chuột vào nó là bắt đầu kéo file như Explorer (cho cả Chép lẫn Chuyển).
param([string]$File, [string]$Out, [int]$X = 20, [int]$Y = 20)
Add-Type -AssemblyName System.Windows.Forms, System.Drawing
$f = New-Object System.Windows.Forms.Form
$f.Text = 'KeoTha'; $f.FormBorderStyle = 'None'; $f.StartPosition = 'Manual'; $f.TopMost = $true; $f.ShowInTaskbar = $false
$f.Location = New-Object System.Drawing.Point($X, $Y); $f.Size = New-Object System.Drawing.Size(120, 60); $f.BackColor = 'Yellow'
$f.Add_MouseDown({
  $l = New-Object System.Collections.Specialized.StringCollection; [void]$l.Add($File)
  $d = New-Object System.Windows.Forms.DataObject; $d.SetFileDropList($l)
  $r = $f.DoDragDrop($d, [System.Windows.Forms.DragDropEffects]'Copy, Move')
  Set-Content -Path $Out -Value "$r"
  $f.Close()
})
[System.Windows.Forms.Application]::Run($f)
