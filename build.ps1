param([switch]$Package,[switch]$CoreOnly)
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$version = (Get-Content -LiteralPath 'VERSION' -Raw).Trim()
if ($env:JAVA_HOME) { $env:Path = "$env:JAVA_HOME\bin;$env:Path" }
function Invoke-JdkTool {
    param([string]$Tool, [string[]]$Arguments)
    & $Tool @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$Tool failed with code $LASTEXITCODE" }
}
New-Item -ItemType Directory -Force -Path 'build','dist' | Out-Null
$work = Join-Path 'build' ("compile-" + [guid]::NewGuid().ToString('N'))
$classes = Join-Path $work 'main'
$tests = Join-Path $work 'tests'
$inputDir = Join-Path $work 'jar'
New-Item -ItemType Directory -Path $classes,$tests,$inputDir -Force | Out-Null
try {
    $core = Join-Path $work 'core'
    $coreTests = Join-Path $work 'core-tests'
    $coreJar = Join-Path $work 'ProPlantUML-core.jar'
    New-Item -ItemType Directory -Path $core,$coreTests -Force | Out-Null
    $coreSources = @(foreach ($component in @('activity','core','engine','layout')) {
        Get-ChildItem (Join-Path 'src\main\java\proplantuml' $component) -Recurse -Filter *.java |
            Sort-Object FullName | ForEach-Object { $_.FullName }
    })
    foreach ($renderer in @('Painter','Theme','Symbols','Notation','Svg')) {
        $coreSources += "src\main\java\proplantuml\desktop\$renderer.java"
    }
    Invoke-JdkTool javac (@('--release','21','-encoding','UTF-8','-d',$core) + $coreSources)
    Invoke-JdkTool javac @('--release','21','-encoding','UTF-8','-cp',$core,'-d',$coreTests,'src\test\java\proplantuml\engine\CoreChecks.java')
    Invoke-JdkTool java @('-Djava.awt.headless=true','-cp',"$core;$coreTests",'proplantuml.engine.CoreChecks')
    Invoke-JdkTool jar @('--create','--date=2025-01-01T00:00:00Z','--file',$coreJar,'-C',$core,'.','LICENSE','NOTICE')
    Invoke-JdkTool jdeps @('--print-module-deps',$coreJar)
    Copy-Item $coreJar build\ProPlantUML-core.jar -Force
    if ($CoreOnly) { return }
    $mainSources = @(Get-ChildItem src\main\java -Recurse -Filter *.java | Sort-Object FullName | ForEach-Object { $_.FullName })
    $testSources = @(Get-ChildItem src\test\java -Recurse -Filter *.java | Sort-Object FullName | ForEach-Object { $_.FullName })
    Invoke-JdkTool javac (@('--release','21','-encoding','UTF-8','-d',$classes) + $mainSources)
    Invoke-JdkTool javac (@('--release','21','-encoding','UTF-8','-d',$tests,'-cp',$classes) + $testSources)
    foreach ($test in @('proplantuml.Checks','proplantuml.desktop.WindowChecks')) {
        Invoke-JdkTool java @('-Djava.awt.headless=true','-cp',"$classes;$tests",$test)
    }
    $jar = Join-Path $inputDir 'ProPlantUML.jar'
    Invoke-JdkTool jar @('--create','--date=2025-01-01T00:00:00Z','--file',$jar,'--main-class','proplantuml.Main','-C',$classes,'.','LICENSE','NOTICE')
    Invoke-JdkTool jdeps @('--print-module-deps',$jar)
    Copy-Item $jar dist\ProPlantUML.jar -Force
    if ($Package) {
        $runtime = Join-Path $work 'runtime'
        Invoke-JdkTool jlink @('--add-modules','java.desktop','--strip-debug','--no-header-files','--no-man-pages','--output',$runtime)
        $icon = Join-Path $work 'Icon.ico'
        Invoke-JdkTool java @('-Djava.awt.headless=true','packaging/Icon.java',$icon)
        Invoke-JdkTool jpackage @('--type','app-image','--dest',$work,'--name','ProPlantUML','--app-version',$version,'--icon',$icon,'--input',$inputDir,'--main-jar','ProPlantUML.jar','--main-class','proplantuml.Main','--runtime-image',$runtime,'--java-options','-Xmx512m')
        $app = Join-Path $work 'ProPlantUML'
        foreach ($test in @('proplantuml.Checks','proplantuml.desktop.WindowChecks')) {
            Invoke-JdkTool "$app\runtime\bin\java.exe" @('-Djava.awt.headless=true','-cp',"$app\app\ProPlantUML.jar;$tests",$test)
        }
        Invoke-JdkTool "$app\runtime\bin\java.exe" @('-Djava.awt.headless=false','-cp',"$app\app\ProPlantUML.jar;$tests",'proplantuml.desktop.DesktopSmoke')
        $java = (Get-Command jlink.exe -CommandType Application).Source
        $jdk = Split-Path (Split-Path $java)
        $release = Get-Content -LiteralPath (Join-Path $jdk 'release')
        if ($release -contains 'OS_ARCH="aarch64"') { $arch='arm64' }
        elseif ($release -contains 'OS_ARCH="amd64"' -or $release -contains 'OS_ARCH="x86_64"') { $arch='x64' }
        else { throw 'Expected an ARM64 or x64 JDK' }
        if ($env:EXPECTED_ARCH -and $arch -ne $env:EXPECTED_ARCH) { throw "Unexpected JDK architecture $arch" }
        $exe = Join-Path $app 'ProPlantUML.exe'
        $pe = [IO.File]::ReadAllBytes((Resolve-Path $exe).Path)
        $machine = [BitConverter]::ToUInt16($pe, [BitConverter]::ToInt32($pe, 60) + 4)
        if (($arch -eq 'arm64' -and $machine -ne 0xAA64) -or ($arch -eq 'x64' -and $machine -ne 0x8664)) {
            throw 'Launcher architecture mismatch'
        }
        Compress-Archive -Path $app -DestinationPath "dist\ProPlantUML-Windows-$arch-$version.zip" -Force
    }
} finally {
    Remove-Item -LiteralPath $work -Recurse -Force
}
