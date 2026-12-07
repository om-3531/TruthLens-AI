# Compile the project
Write-Host "Compiling project..."

# Create output directory
New-Item -ItemType Directory -Force -Path "target/classes"

# Copy config file
Copy-Item "src/main/resources/config.properties" "target/classes/config.properties"

# Get all Java files
$javaFiles = Get-ChildItem -Path "src/main/java" -Recurse -Filter "*.java"

# Build classpath
$classpath = (Get-ChildItem -Path "lib" -Filter "*.jar" | ForEach-Object { $_.FullName }) -join ";"

# Compile each file
foreach ($file in $javaFiles) {
    javac -d target/classes -cp "$classpath;target/classes" $file.FullName
}

if ($LASTEXITCODE -eq 0) {
    Write-Host "Compilation successful!" -ForegroundColor Green
} else {
    Write-Host "Compilation failed!" -ForegroundColor Red
}
