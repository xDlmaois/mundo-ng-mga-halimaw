param(
    [ValidateSet("app-image", "msi", "both")]
    [string]$Type = "both"
)

$ErrorActionPreference = "Stop"
$projectRoot = $PSScriptRoot
$pom = [xml](Get-Content -Raw (Join-Path $projectRoot "pom.xml"))
$namespace = New-Object System.Xml.XmlNamespaceManager($pom.NameTable)
$namespace.AddNamespace("m", $pom.DocumentElement.NamespaceURI)
$version = $pom.SelectSingleNode("/m:project/m:version", $namespace).InnerText
$javafxVersion = $pom.SelectSingleNode("/m:project/m:properties/m:javafx.version", $namespace).InnerText
$name = "GOATED"
$icon = Join-Path $projectRoot "src\main\resources\ui\finledger.ico"
$appInput = Join-Path $projectRoot "target\app-input"
$javafxModules = Join-Path $projectRoot "target\javafx-modules"
$distRoot = Join-Path $projectRoot "target\dist"

if (($Type -eq "msi" -or $Type -eq "both") -and
    (-not (Get-Command candle.exe -ErrorAction SilentlyContinue) -or
     -not (Get-Command light.exe -ErrorAction SilentlyContinue))) {
    throw "WiX Toolset 3 must be installed and candle.exe and light.exe must be on PATH to build an MSI. Install WiX, then reopen the terminal; use -Type app-image to skip the MSI."
}
if (-not (Test-Path $icon)) {
    throw "Windows icon file was not found: $icon"
}

Push-Location $projectRoot
try {
    if (Test-Path $appInput) {
        Remove-Item $appInput -Recurse -Force
    }
    New-Item -ItemType Directory -Path $appInput -Force | Out-Null

    & mvn package
    if ($LASTEXITCODE -ne 0) {
        throw "Maven build failed with exit code $LASTEXITCODE."
    }

    $jar = Join-Path $projectRoot "target\accounting-system-$version.jar"
    if (-not (Test-Path $jar)) {
        throw "Expected application JAR was not created: $jar"
    }
    Copy-Item $jar $appInput -Force

    if (Test-Path $javafxModules) {
        Remove-Item $javafxModules -Recurse -Force
    }
    New-Item -ItemType Directory -Path $javafxModules -Force | Out-Null
    foreach ($module in @("javafx-base", "javafx-graphics", "javafx-controls")) {
        $moduleJar = Join-Path $appInput "$module-$javafxVersion-win.jar"
        if (-not (Test-Path $moduleJar)) {
            throw "Expected JavaFX Windows module was not copied: $moduleJar"
        }
        Copy-Item $moduleJar $javafxModules
    }
    Remove-Item (Join-Path $appInput "javafx-*.jar") -Force

    $jpackage = Join-Path $env:JAVA_HOME "bin\jpackage.exe"
    if (-not (Test-Path $jpackage)) {
        throw "jpackage.exe was not found under JAVA_HOME. Use a JDK 25 installation."
    }

    $commonArgs = @(
        "--input", $appInput,
        "--main-jar", (Split-Path $jar -Leaf),
        "--main-class", "Main",
        "--name", $name,
        "--icon", $icon,
        "--app-version", $version,
        "--vendor", "GOATED",
        "--description", "GOATED accounting desktop application",
        "--module-path", $javafxModules,
        "--add-modules", "javafx.controls,java.sql,java.desktop",
        "--java-options", "--enable-native-access=ALL-UNNAMED"
    )

    if ($Type -eq "app-image" -or $Type -eq "both") {
        $imageDir = Join-Path $distRoot "app-image"
        $imagePath = Join-Path $imageDir $name
        if (Test-Path $imagePath) {
            Remove-Item $imagePath -Recurse -Force
        }
        New-Item -ItemType Directory -Path $imageDir -Force | Out-Null

        & $jpackage @commonArgs --type app-image --dest $imageDir
        if ($LASTEXITCODE -ne 0) {
            throw "jpackage failed to create the Windows app image (exit code $LASTEXITCODE)."
        }
    }

    if ($Type -eq "msi" -or $Type -eq "both") {
        $installerDir = Join-Path $distRoot "installer"
        $installerPath = Join-Path $installerDir "$name-$version.msi"
        if (Test-Path $installerPath) {
            Remove-Item $installerPath -Force
        }
        New-Item -ItemType Directory -Path $installerDir -Force | Out-Null

        & $jpackage @commonArgs `
            --type msi `
            --dest $installerDir `
            --win-menu `
            --win-menu-group "GOATED" `
            --win-shortcut `
            --win-upgrade-uuid "c65249e2-5065-4db4-bb5d-bd83f86fe8dc"
        if ($LASTEXITCODE -ne 0) {
            throw "jpackage failed to create the MSI installer (exit code $LASTEXITCODE)."
        }
    }

    Write-Host "Packaging complete. Output: $distRoot"
}
finally {
    Pop-Location
}
