# 🛡️ Fake News Detector - Complete Setup Guide

## 📋 Table of Contents
1. [System Requirements](#system-requirements)
2. [Installation Steps](#installation-steps)
3. [Configuration](#configuration)
4. [Running the Application](#running-the-application)
5. [How to Use](#how-to-use)
6. [Troubleshooting](#troubleshooting)

---

## 🖥️ System Requirements

### Required Software:
- **Java JDK 17 or higher** - [Download Java](https://www.oracle.com/java/technologies/downloads/)
- **MySQL 8.0+** - [Download MySQL](https://dev.mysql.com/downloads/installer/)
- **Internet Connection** - For Gemini API calls

### Check if Java is installed:
```powershell
java -version
javac -version
```

You should see version 17 or higher.

---

## 📥 Installation Steps

### Step 1: Extract Project
1. Extract the `JAVAPROM` folder to your desired location
2. Open PowerShell/Command Prompt
3. Navigate to project folder:
   ```powershell
   cd path\to\JAVAPROM
   ```

### Step 2: Install MySQL
1. Download and install MySQL Server
2. During installation:
   - Set a **root password** (remember this!)
   - Note the **port number** (default: 3306 or 3307)
   - Make sure MySQL service is running

### Step 3: Start MySQL Service
Open PowerShell **as Administrator** and run:
```powershell
net start MySQL80
```

Or start it from:
- Windows Services (Press `Win + R`, type `services.msc`)
- Find "MySQL80" and click "Start"

---

## ⚙️ Configuration

### Step 1: Create Database
1. Open PowerShell and connect to MySQL:
   ```powershell
   mysql -u root -p -P 3307
   ```
   *(Use port 3306 if that's your MySQL port)*

2. Enter your MySQL password

3. Copy and paste these SQL commands:
   ```sql
   CREATE DATABASE IF NOT EXISTS fakenews_db;
   USE fakenews_db;

   CREATE TABLE IF NOT EXISTS users (
       id INT AUTO_INCREMENT PRIMARY KEY,
       username VARCHAR(50) UNIQUE NOT NULL,
       email VARCHAR(100) UNIQUE NOT NULL,
       password VARCHAR(255) NOT NULL,
       full_name VARCHAR(100) NOT NULL,
       created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
       last_login TIMESTAMP NULL,
       INDEX idx_username (username),
       INDEX idx_email (email)
   ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

   CREATE TABLE IF NOT EXISTS analysis_history (
       id INT AUTO_INCREMENT PRIMARY KEY,
       user_id INT NOT NULL,
       news_text TEXT NOT NULL,
       result VARCHAR(20) NOT NULL,
       confidence_score DECIMAL(5,2),
       analysis_date TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
       FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
       INDEX idx_user_id (user_id),
       INDEX idx_analysis_date (analysis_date)
   ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

   exit;
   ```

### Step 2: Get FREE Gemini API Key
1. Visit: https://makersuite.google.com/app/apikey
2. Sign in with your Google account
3. Click **"Create API Key"**
4. Copy the API key (looks like: `AIzaSy...`)

### Step 3: Configure Application
1. Open file: `src/main/resources/config.properties`
2. Update these settings:

   ```properties
   # Database Configuration
   db.url=jdbc:mysql://localhost:3307/fakenews_db
   db.username=root
   db.password=YOUR_MYSQL_PASSWORD

   # Gemini API Configuration
   gemini.api.key=YOUR_GEMINI_API_KEY_HERE
   gemini.api.url=https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent
   ```

   **Replace:**
   - `YOUR_MYSQL_PASSWORD` with your actual MySQL password
   - `YOUR_GEMINI_API_KEY_HERE` with your Gemini API key
   - Change port `3307` to `3306` if your MySQL uses port 3306

---

## 🚀 Running the Application

### Method 1: Using PowerShell Scripts (Recommended)

1. **Download Dependencies** (First time only):
   ```powershell
   .\download-deps.ps1
   ```

2. **Compile the Project**:
   ```powershell
   .\compile.ps1
   ```

3. **Run the Application**:
   ```powershell
   .\run.ps1
   ```

### Method 2: All-in-One Command
```powershell
.\compile.ps1; .\run.ps1
```

### Expected Output:
```
Compiling project...
Compilation successful!
Starting Fake News Detector...
```

The application window will open automatically! 🎉

---

## 📖 How to Use

### First Time - Register Account
1. Click **"Create New Account"** button
2. Fill in your details:
   - Full Name
   - Email
   - Username (at least 3 characters)
   - Password (at least 6 characters)
   - Confirm Password
3. Click **"REGISTER"**
4. You'll see "Registration successful!" message

### Login
1. Enter your **Username** and **Password**
2. Click **"LOGIN"**
3. Dashboard will open

### Analyze News
1. In the left panel, paste or type news text (minimum 50 characters)
2. Click **"🔍 Analyze News"** button
3. Wait for AI analysis (5-10 seconds)
4. Results will appear on the right side showing:
   - ✓ LIKELY REAL NEWS (Green)
   - ⚠️ LIKELY FAKE NEWS (Red)
   - ⚡ UNCERTAIN (Orange)
5. Read the detailed analysis and reasoning

### Clear & Logout
- Click **"Clear"** to reset the text area
- Click **"Logout"** to return to login screen

---

## 🔧 Troubleshooting

### Problem: "MySQL connection failed"
**Solution:**
- Check if MySQL service is running
- Verify port number (3306 or 3307)
- Check username/password in `config.properties`
- Make sure `fakenews_db` database exists

### Problem: "API call failed: 404"
**Solution:**
- Verify your Gemini API key is correct
- Check internet connection
- Make sure API URL in config is correct

### Problem: "Compilation failed"
**Solution:**
- Check if Java 17+ is installed: `java -version`
- Re-run: `.\download-deps.ps1`
- Delete `target` folder and compile again

### Problem: "Could not find or load main class"
**Solution:**
```powershell
.\compile.ps1
Copy-Item "src/main/resources/config.properties" "target/classes/config.properties" -Force
.\run.ps1
```

### Problem: Application window doesn't open
**Solution:**
- Check PowerShell for error messages
- Make sure all dependencies are downloaded
- Verify Java is installed correctly

---

## 📂 Project Structure
```
JAVAPROM/
├── src/
│   ├── main/
│   │   ├── java/com/fakenews/
│   │   │   ├── Main.java           # Entry point
│   │   │   ├── dao/                # Database operations
│   │   │   ├── model/              # Data models
│   │   │   ├── service/            # Gemini API service
│   │   │   ├── ui/                 # User interface
│   │   │   └── util/               # Database connection
│   │   └── resources/
│   │       └── config.properties   # Configuration file
├── database/
│   └── schema.sql                  # Database setup
├── lib/                            # Downloaded JAR files
├── target/                         # Compiled classes
├── download-deps.ps1               # Download dependencies
├── compile.ps1                     # Compile script
├── run.ps1                         # Run script
└── README.md                       # Project info
```

---

## 🎯 Quick Start Checklist

- [ ] Java 17+ installed
- [ ] MySQL installed and running
- [ ] Database created using `schema.sql`
- [ ] `config.properties` updated with:
  - [ ] MySQL password
  - [ ] Gemini API key
  - [ ] Correct MySQL port
- [ ] Dependencies downloaded (`.\download-deps.ps1`)
- [ ] Project compiled (`.\compile.ps1`)
- [ ] Application running (`.\run.ps1`)

---

## 💡 Tips
- Keep your Gemini API key **confidential**
- Don't share your MySQL password
- Internet connection required for news analysis
- Gemini API has free tier rate limits
- Analysis works best with at least 50 characters of text
- Register only once, then use login

---

## 🆘 Need Help?
If you face any issues:
1. Check the error message in PowerShell
2. Review the Troubleshooting section above
3. Make sure all prerequisites are installed
4. Verify configuration settings

---

## ✨ Features
- ✅ Secure user registration and login
- ✅ AI-powered fake news detection using Google Gemini
- ✅ Modern, user-friendly interface
- ✅ Real-time analysis with loading indicators
- ✅ Color-coded results (Green/Red/Orange)
- ✅ Password encryption for security
- ✅ MySQL database for user management

---

**Enjoy detecting fake news! 🛡️**
