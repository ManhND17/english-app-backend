param([Parameter(Mandatory)][string]$Out)
$ErrorActionPreference='Stop'
Add-Type -AssemblyName System.Speech
New-Item -Force -ItemType Directory $Out | Out-Null
$lines=@('Could I have a cup of tea please','I would like a return ticket','The train leaves at nine tomorrow','She has lived here for three years','My brother works at a small school','We visited the museum last weekend','How much does this jacket cost','Turn left at the next traffic light','I am looking for the science library','There are two chairs in the kitchen','The weather was cold and rainy','Please speak a little more slowly')
$rows=foreach($voice in @('Microsoft David Desktop','Microsoft Zira Desktop')){
 $ss=New-Object System.Speech.Synthesis.SpeechSynthesizer
 $ss.SelectVoice($voice)
 for($i=0;$i -lt $lines.Count;$i++){
   $id=$voice.Split(' ')[1]+'-'+($i+1)
   $ss.SetOutputToWaveFile((Join-Path $Out ($id+'.wav')))
   $ss.Speak($lines[$i])
   $ss.SetOutputToNull()
   [pscustomobject]@{id=$id;voice=$voice;reference=$lines[$i]}
 }
 $ss.Dispose()
}
$rows | Export-Csv (Join-Path $Out 'references.csv') -NoTypeInformation -Encoding UTF8
