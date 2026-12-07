# Run the application
Write-Host "Starting Fake News Detector..." -ForegroundColor Cyan

# Build classpath
$classpath = "target/classes"
$libs = (Get-ChildItem -Path "lib" -Filter "*.jar" | ForEach-Object { $_.FullName }) -join ";"
$fullClasspath = "$classpath;$libs"

# Run the application
java -cp $fullClasspath com.fakenews.Main

if ($LASTEXITCODE -ne 0) {
    Write-Host "Application exited with error!" -ForegroundColor Red
}
