param(
 [Parameter(Mandatory)][string]$PaperHome,
 [string]$MinecraftHome="$env:APPDATA/.minecraft",
 [string]$Out="$env:TEMP/dune-desert-build"
)
$ErrorActionPreference='Stop'
function Invoke-CheckedJavaTool($ToolName, [string[]]$ToolArgs) {
 & $ToolName @ToolArgs
 if($LASTEXITCODE -ne 0){throw "$ToolName failed"}
}
function Write-ClassPath($File,$Entries) {
 $path=($Entries -join ';').Replace('\','/')
 @('-classpath',('"'+$path+'"'))|Set-Content $File -Encoding utf8NoBOM
}
New-Item -ItemType Directory -Force $Out|Out-Null
$Out=(Resolve-Path $Out).Path
$work=Join-Path $Out ([guid]::NewGuid().ToString())
New-Item -ItemType Directory $work|Out-Null
Push-Location $work
try {
 $server=@("$PaperHome/versions/26.2/paper-26.2.jar")+(Get-ChildItem "$PaperHome/libraries" -Recurse -Filter *.jar).FullName
 Write-ClassPath server.args $server
 Invoke-CheckedJavaTool javac (@('-proc:none','@server.args','-d','server')+@('Desert','Carryall','Deathstill','Radar','SpiceQuota'|ForEach-Object {"$PSScriptRoot/$_.java"}))
 Invoke-CheckedJavaTool jar @('cf',"$Out/DuneDesert.jar",'-C','server','.','-C',$PSScriptRoot,'plugin.yml')
 Write-ClassPath test.args (@('server','tests')+$server)
 Invoke-CheckedJavaTool javac @('-proc:none','@test.args','-d','tests',"$PSScriptRoot/DesertTest.java")
 Invoke-CheckedJavaTool java @('-ea','@test.args','com.dunerealms.desert.DesertTest')
 Invoke-CheckedJavaTool jar @('xf',"$MinecraftHome/mods/fabric-api-0.170.0+26.3.jar",'META-INF/jars/fabric-networking-api-v1-6.4.6+4db312d15d.jar')
 $client=@("$MinecraftHome/versions/26.3/26.3.jar")+(Get-ChildItem META-INF/jars/*.jar).FullName+(Get-ChildItem "$MinecraftHome/libraries" -Recurse -Filter *.jar|Where-Object {$_.FullName -match 'fabric-loader-0.20.1|sponge-mixin-0.17.5|netty-|brigadier|datafixer|authlib|guava-'}).FullName
 Write-ClassPath client.args $client
 Invoke-CheckedJavaTool javac (@('-proc:none','@client.args','-d','client')+(Get-ChildItem "$PSScriptRoot/client/*.java").FullName)
 Invoke-CheckedJavaTool jar @('cf',"$Out/DuneRadar.jar",'-C','client','.','-C',"$PSScriptRoot/client",'fabric.mod.json','-C',"$PSScriptRoot/client",'duneradar.mixins.json')
} finally {Pop-Location}
