# Skill Assessment & Recommendation System

An interactive web-based platform designed to assess students' technical skills, analyze their performance, and provide personalized topic-wise recommendations for improvement.

🌐 **[Visit Live Website](https://skillassessment-recommendationsyste.vercel.app)**

---

## 📌 About the Project

The Skill Assessment & Recommendation System helps students evaluate their knowledge in Java, SQL, and Python through timed assessments. Based on their performance, the system identifies areas that need improvement and provides topic-specific recommendations.

It also includes an Admin Dashboard to manage questions, monitor students, and analyze assessment performance.

## 🚀 Features

### 👨‍🎓 Student Module

- Student registration and login
- Skill assessments for Java, SQL, and Python
- Random selection of 25 questions per assessment
- 25-minute assessment timer
- Automatic submission when the timer expires
- Instant score calculation
- Topic-wise performance analysis
- Personalized improvement recommendations
- Assessment history
- Detailed answer review
- Correct and incorrect answer analysis
- Printable assessment report
- Student profile management
- Password change

### 👨‍💼 Admin Module

- Admin authentication
- Interactive admin dashboard
- Dashboard statistics
- Add new questions
- Edit existing questions
- Delete questions
- Search and filter questions
- Manage students
- View student assessment performance
- Search and filter performance records
- Skill-based question management

## 🛠️ Technology Stack

| Category | Technologies |
|---|---|
| Frontend | HTML5, CSS3, JavaScript |
| Backend | Java, Java HttpServer |
| Database | MySQL |
| Database Connectivity | JDBC |
| Authentication | PBKDF2 |
| Version Control | Git & GitHub |
| Containerization | Docker |
| Frontend Hosting | Vercel |
| Backend Hosting | Render |
| Database Hosting | Railway |
| IDE | Visual Studio Code |

## 🏗️ System Architecture

```text
          User / Student / Admin
                    |
                    v
          Frontend (Vercel)
        HTML + CSS + JavaScript
                    |
                    v
           Backend (Render)
        Java HttpServer + JDBC
                    |
                    v
          Database (Railway)
                  MySQL
```

## 📂 Project Structure

```text
SkillAssessmentSystem/
│
├── src/                 # Java backend source files
├── web/                 # Frontend files
│   ├── api-config.js
│   ├── script.js
│   ├── admin.js
│   ├── admin.css
│   ├── dashboard.html
│   ├── admin-login.html
│   ├── admin-dashboard.html
│   ├── admin-questions.html
│   ├── admin-students.html
│   └── admin-performance.html
│
├── lib/                 # MySQL JDBC connector
├── Dockerfile           # Backend container configuration
├── .dockerignore
├── .gitignore
└── README.md
```

## ⚙️ How It Works

1. The student registers and logs into the system.
2. The student selects a skill: Java, SQL, or Python.
3. The system randomly retrieves 25 questions from the database.
4. The student completes the assessment within 25 minutes.
5. The system automatically submits the assessment when the timer expires.
6. The backend evaluates the answers and calculates the score.
7. Topic-wise performance is analyzed.
8. Personalized recommendations are generated based on performance.
9. Students can review their answers and previous assessments.
10. Administrators can manage questions and monitor student performance.

## 📊 Database Overview

The database includes tables for:

- Students
- Skills
- Questions
- Assessments
- Assessment Answers
- Skill Results
- Recommendations
- Administrators

The system supports assessments across three technical skills:

- Java
- SQL
- Python

## 💻 Run the Project Locally

### Prerequisites

- Java JDK 21
- MySQL Server
- MySQL Workbench
- Git
- Visual Studio Code
- MySQL JDBC Connector

### 1. Clone the Repository

```bash
git clone https://github.com/aswitha-06/Skill_Assessment_-_Recommendation_System.git
```

### 2. Navigate to the Project

```bash
cd Skill_Assessment_-_Recommendation_System
```

### 3. Configure Database Environment Variables

Configure the following environment variables with your database credentials:

```text
SKILL_DB_URL=jdbc:mysql://localhost:3306/skill_assessment
SKILL_DB_USER=your_username
SKILL_DB_PASSWORD=your_password
```

Do not upload actual database credentials to GitHub.

### 4. Compile the Backend

For Windows PowerShell:

```powershell
javac -cp "lib/*" -d out src/*.java
```

### 5. Run the Backend

```powershell
java -cp "out;lib/*" UnifiedServer
```

The backend runs locally at:

```text
http://localhost:8080
```

### 6. Run the Frontend

Open the `web` folder using the Live Server extension in VS Code.

## ☁️ Deployment

| Component | Platform |
|---|---|
| Frontend | Vercel |
| Backend | Render |
| Database | Railway |
| Source Code | GitHub |

### Live Links

- 🌐 **[Live Application](https://skillassessment-recommendationsyste.vercel.app)**
- ⚙️ **[Backend API](https://skill-assessment-backend-cwds.onrender.com)**
- 💻 **[GitHub Repository](https://github.com/aswitha-06/Skill_Assessment_-_Recommendation_System)**

## 🎯 Future Enhancements

- Server-side assessment timer
- Improved authentication and authorization
- Additional technical skills
- Advanced performance analytics
- Graphical progress visualization
- AI-based personalized learning recommendations
- Certificate generation

## 🎓 Project Details

**Project Title:** Skill Assessment & Recommendation System

**Institution:** Srinivasa Ramanujan Institute of Technology, Anantapur

**Department:** Computer Science and Engineering

**Project Duration:** February 2026 – March 2026

## 👩‍💻 Developer

**Aswitha M.**

B.Tech – Computer Science and Engineering

Srinivasa Ramanujan Institute of Technology, Anantapur

GitHub: [@aswitha-06](https://github.com/aswitha-06)

---

⭐ If you find this project useful, feel free to give it a star!
