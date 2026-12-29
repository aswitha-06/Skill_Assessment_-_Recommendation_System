const registerForm = document.getElementById("registerForm");

if (registerForm) {

    registerForm.addEventListener("submit", async function(event) {

        event.preventDefault();

        const name = document.getElementById("name").value;

        const email = document.getElementById("email").value;

        const password = document.getElementById("password").value;

        const message = document.getElementById("message");

        const formData = new URLSearchParams();

        formData.append("name", name);

        formData.append("email", email);

        formData.append("password", password);

        try {

            const response = await fetch(

                `${BASE_URL}/register`,

                {

                    method: "POST",

                    headers: {

                        "Content-Type": "application/x-www-form-urlencoded"

                    },

                    body: formData

                }

            );

            const result = await response.text();

            message.textContent = result;

            if (response.ok) {

                message.style.color = "green";

                registerForm.reset();

            } else {

                message.style.color = "red";

            }

        } catch (error) {

            message.textContent = "Unable to connect to the server.";

            message.style.color = "red";

        }

    });

}

// ==========================================

// STUDENT LOGIN

// ==========================================

const loginForm = document.getElementById("loginForm");

if (loginForm) {

    loginForm.addEventListener("submit", async function(event) {

        event.preventDefault();

        const email = document.getElementById("email").value;

        const password = document.getElementById("password").value;

        const message = document.getElementById("message");

        const formData = new URLSearchParams();

        formData.append("email", email);

        formData.append("password", password);

        try {

            const response = await fetch(

                `${BASE_URL}/login`,

                {

                    method: "POST",

                    headers: {

                        "Content-Type": "application/x-www-form-urlencoded"

                    },

                    body: formData

                }

            );

            const result = await response.json();

            if (response.ok) {

                localStorage.setItem(

                    "studentId",

                    result.student_id

                );

                localStorage.setItem(

                    "studentName",

                    result.student_name

                );

                localStorage.setItem(

                    "studentEmail",

                    result.email

                );

                message.style.color = "green";

                message.textContent = "Login successful! Redirecting...";

                setTimeout(function() {

                    window.location.href = "dashboard.html";

                }, 1000);

            } else {

                message.style.color = "red";

                message.textContent = result.message;

            }

        } catch (error) {

            message.textContent = "Unable to connect to the server.";

            message.style.color = "red";

        }

    });

}

// ==========================================

// START ASSESSMENT

// ==========================================

function startAssessment(skill) {

    window.location.href =

        "assessment.html?skill=" + encodeURIComponent(skill);

}

// ==========================================

// LOAD ASSESSMENT QUESTIONS

// ==========================================

const questionText = document.getElementById("questionText");

if (questionText) {

    const params = new URLSearchParams(window.location.search);

    const skill = params.get("skill");

    let questions = [];

    let currentIndex = 0;

    let userAnswers = [];

    // Assessment Timer Variables

    const assessmentDuration = 25 * 60;

    let timeRemaining = assessmentDuration;

    let timerInterval = null;

    let assessmentSubmitted = false;

    // ======================================

    // ASSESSMENT TIMER

    // ======================================

    function startTimer() {

        const timerDisplay =
            document.getElementById("timerDisplay");

        if (!timerDisplay || timerInterval) {
            return;
        }

        timerInterval = setInterval(function() {

            timeRemaining = Math.max(0, timeRemaining - 1);

            const minutes = Math.floor(timeRemaining / 60);
            const seconds = timeRemaining % 60;

            timerDisplay.textContent =
                String(minutes).padStart(2, "0") + ":" +
                String(seconds).padStart(2, "0");

            if (timeRemaining <= 60) {
                timerDisplay.style.color = "red";
            }

            if (timeRemaining <= 0) {

                clearInterval(timerInterval);
                timerInterval = null;

                timerDisplay.textContent = "00:00";

                if (!assessmentSubmitted) {
                    autoSubmitAssessment();
                }
            }

        }, 1000);
    }

    const questionNumber = document.getElementById("questionNumber");

    const skillTitle = document.getElementById("skillTitle");

    const optionsContainer = document.getElementById("optionsContainer");

    const nextButton = document.getElementById("nextButton");

    const submitButton = document.getElementById("submitButton");

    const message = document.getElementById("assessmentMessage");

    // ======================================

    // LOAD QUESTIONS FROM JAVA SERVER

    // ======================================

    async function autoSubmitAssessment() {

        if (assessmentSubmitted) {

            return;

        }

        assessmentSubmitted = true;

        const studentId =

            localStorage.getItem("studentId");

        if (!studentId) {

            message.textContent =

                "Please login before submitting.";

            message.style.color = "red";

            return;

        }

        // Save the currently selected answer

        const selected = document.querySelector(

            'input[name="answer"]:checked'

        );

        if (selected) {

            userAnswers[currentIndex] = selected.value;

        }

        // Prepare answers

        const answers = questions

            .map(function(question, index) {

                if (!userAnswers[index]) {

                    return null;

                }

                return question.question_id +

                    ":" + userAnswers[index];

            })

            .filter(Boolean)

            .join(",");

        const formData = new URLSearchParams();

        formData.append("studentId", studentId);

        formData.append("skill", skill);

        formData.append("answers", answers);

        formData.append(
            "questionIds",
            questions.map(question => question.question_id).join(",")
        );

        formData.append("autoSubmit", "true");

        message.textContent =

            "Time is over! Submitting your assessment...";

        message.style.color = "red";

        nextButton.disabled = true;

        submitButton.disabled = true;

        confirmSubmitButton.disabled = true;

        submitConfirmation.style.display = "none";

        try {

            const response = await fetch(

                `${BASE_URL}/submit`,

                {

                    method: "POST",

                    headers: {

                        "Content-Type":

                            "application/x-www-form-urlencoded"

                    },

                    body: formData

                }

            );

            const result = await response.json();

            if (response.ok) {

                localStorage.setItem("resultSkill", skill);

                localStorage.setItem(
                    
                    "resultAssessmentId", result.assessment_id
                
                );

                localStorage.setItem(

                    "resultScore", result.score

                );

                localStorage.setItem(

                    "resultTotal", result.total_questions

                );

                localStorage.setItem(

                    "resultPercentage", result.percentage

                );

                window.location.href = "result.html";

            } else {

                assessmentSubmitted = false;

                message.textContent =
                    result.message ||
                    result.error ||
                    "Unable to submit assessment. Please retry.";

                message.style.color = "red";

                const retryButton = document.createElement("button");

                retryButton.textContent = "Retry Submission";

                retryButton.onclick = function() {

                    retryButton.remove();

                    autoSubmitAssessment();

                };

                message.appendChild(retryButton);
            }

        } catch (error) {

            assessmentSubmitted = false;

            message.textContent =
                "Automatic submission failed. Please retry.";

            message.style.color = "red";

            const retryButton = document.createElement("button");

            retryButton.textContent = "Retry Submission";

            retryButton.onclick = function() {

                retryButton.remove();

                autoSubmitAssessment();

            };

            message.appendChild(retryButton);
        }

    }

    async function loadQuestions() {

        if (!skill) {

            questionText.textContent = "Please select a skill.";

            return;

        }

        try {

            const response = await fetch(

                `${BASE_URL}/questions?skill=` +

                encodeURIComponent(skill)

            );

            const data = await response.json();

            if (!response.ok) {

                throw new Error(

                    data.error || "Unable to load questions."

                );

            }

            questions = data.questions;

            if (questions.length === 0) {

                questionText.textContent = "No questions available.";

                questionNumber.textContent = "";

                optionsContainer.style.display = "none";

                nextButton.style.display = "none";

                submitButton.style.display = "none";

                return;

            }

            displayQuestion();

            startTimer();

        } catch (error) {

            questionText.textContent = error.message;

            questionNumber.textContent = "";

        }

    }

    // ======================================

    // DISPLAY CURRENT QUESTION

    // ======================================

    function displayQuestion() {

        const question = questions[currentIndex];

        questionNumber.textContent =

            "Question " + (currentIndex + 1) +

            " of " + questions.length;

        

        const progressBar = document.getElementById("progressBar");

        const progress =

            ((currentIndex + 1) / questions.length) * 100;

        progressBar.style.width = progress + "%";

        

        questionText.textContent = question.question_text;

        document.getElementById("optionA").textContent =

            question.option_a;

        document.getElementById("optionB").textContent =

            question.option_b;

        document.getElementById("optionC").textContent =

            question.option_c;

        document.getElementById("optionD").textContent =

            question.option_d;

        // Clear previous selection

        document.querySelectorAll('input[name="answer"]').forEach(

            radio => radio.checked = false

        );

        message.textContent = "";

        // Show appropriate button

        if (currentIndex === questions.length - 1) {

            nextButton.style.display = "none";

            submitButton.style.display = "inline-block";

        } else {

            nextButton.style.display = "inline-block";

            submitButton.style.display = "none";

        }

    }

    // ======================================

    // NEXT QUESTION BUTTON

    // ======================================

    nextButton.addEventListener("click", function() {

        const selected = document.querySelector(

            'input[name="answer"]:checked'

        );

        if (!selected) {

            message.textContent = "Please select an answer.";

            message.style.color = "red";

            return;

        }

        // Store selected answer

        userAnswers[currentIndex] = selected.value;

        currentIndex++;

        displayQuestion();

    });

    // ======================================

    // SUBMIT ASSESSMENT BUTTON

    // ======================================

    

    const submitConfirmation =

        document.getElementById("submitConfirmation");

    const confirmSubmitButton =

        document.getElementById("confirmSubmitButton");

    const cancelSubmitButton =

        document.getElementById("cancelSubmitButton");

    // Show confirmation popup

    submitButton.addEventListener("click", function() {

        const selected = document.querySelector(

            'input[name="answer"]:checked'

        );

        if (!selected) {

            message.textContent = "Please select an answer.";

            message.style.color = "red";

            return;

        }

        userAnswers[currentIndex] = selected.value;

        message.textContent = "";

        submitConfirmation.style.display = "block";

    });

    // Cancel submission

    cancelSubmitButton.addEventListener("click", function() {

        submitConfirmation.style.display = "none";

    });

    // Confirm and submit assessment

    confirmSubmitButton.addEventListener("click", async function() {

        if (assessmentSubmitted) {
            return;
        }

        const studentId = localStorage.getItem("studentId");

        if (!studentId) {

            message.textContent = "Please login before submitting.";
            message.style.color = "red";

            return;
        }

        const answers = questions.map(function(question, index) {

            return question.question_id +
                ":" + userAnswers[index];

        }).join(",");

        const questionIds = questions.map(function(question) {

            return question.question_id;

        }).join(",");

        const formData = new URLSearchParams();

        formData.append("studentId", studentId);
        formData.append("skill", skill);
        formData.append("answers", answers);
        formData.append("questionIds", questionIds);
        formData.append("autoSubmit", "false");

        assessmentSubmitted = true;

        confirmSubmitButton.disabled = true;

        message.textContent = "Submitting your assessment...";
        message.style.color = "blue";

        try {

            const response = await fetch(
                `${BASE_URL}/submit`,
                {
                    method: "POST",
                    headers: {
                        "Content-Type":
                            "application/x-www-form-urlencoded"
                    },
                    body: formData
                }
            );

            const result = await response.json();

            if (response.ok) {

                clearInterval(timerInterval);
                timerInterval = null;

                localStorage.setItem("resultSkill", skill);

                localStorage.setItem(
                    "resultAssessmentId",
                    result.assessment_id
                );

                localStorage.setItem(
                    "resultScore",
                    result.score
                );

                localStorage.setItem(
                    "resultTotal",
                    result.total_questions
                );

                localStorage.setItem(
                    "resultPercentage",
                    result.percentage
                );

                window.location.href = "result.html";

            } else {

                assessmentSubmitted = false;

                message.style.color = "red";

                message.textContent =
                    result.message ||
                    "Unable to submit assessment.";

                confirmSubmitButton.disabled = false;

                if (timeRemaining <= 0) {
                    autoSubmitAssessment();
                }
            }

        } catch (error) {

            assessmentSubmitted = false;

            message.style.color = "red";

            message.textContent =
                "Unable to submit assessment. Please try again.";

            confirmSubmitButton.disabled = false;

            if (timeRemaining <= 0) {
                autoSubmitAssessment();
            }
        }
    });

    // ======================================

    // START ASSESSMENT AFTER ACCEPTING INSTRUCTIONS

    // ======================================

    const instructionsScreen =

        document.getElementById("instructionsScreen");

    const acceptInstructions =

        document.getElementById("acceptInstructions");

    const startAssessmentButton =

        document.getElementById("startAssessmentButton");

    const assessmentContent =

        document.getElementById("assessmentContent");

    // Start button is disabled initially

    startAssessmentButton.disabled = true;

    // Enable button only after accepting instructions

    acceptInstructions.addEventListener("change", function() {

        startAssessmentButton.disabled = !acceptInstructions.checked;

    });

    // Display questions after clicking Start

    startAssessmentButton.addEventListener("click", function() {

        if (!acceptInstructions.checked) {

            return;

        }

        instructionsScreen.style.display = "none";

        assessmentContent.style.display = "block";

        skillTitle.textContent = skill + " Assessment";

        loadQuestions();

    });

}

/* =================================

   DISPLAY ASSESSMENT RESULTS

================================= */

    const resultSkill = document.getElementById("resultSkill");

    if (resultSkill) {

        const skill = localStorage.getItem("resultSkill");

        const score = localStorage.getItem("resultScore");

        const total = localStorage.getItem("resultTotal");

        const percentage = localStorage.getItem("resultPercentage");

        const studentId = localStorage.getItem("studentId");

        const assessmentId = localStorage.getItem("resultAssessmentId");

        loadTopicPerformance(assessmentId, studentId);

        // Display assessment result

        resultSkill.textContent = skill + " Assessment";

        document.getElementById("resultScore").textContent =

            score + " / " + total;

        document.getElementById("resultPercentage").textContent =

            percentage + "%";

        const performanceFeedback =

        document.getElementById("performanceFeedback");

    if (percentage >= 80) {

        performanceFeedback.textContent = "Excellent Performance! Keep it up!";

        performanceFeedback.style.color = "green";

    } 

    else if (percentage >= 60) {

        performanceFeedback.textContent = "Good Performance! Keep practicing!";

        performanceFeedback.style.color = "blue";

    } 

    else {

        performanceFeedback.textContent =

            "Needs Improvement. Keep learning and practicing!";

        performanceFeedback.style.color = "red";

    }

    

    // Load recommendations based on incorrect answers

    const recommendationsList =

        document.getElementById("recommendationsList");

    if (!studentId) {

        recommendationsList.textContent =

            "Student information not found. Please log in again.";

    } else {

        fetch(

            `${BASE_URL}/recommendations?skill=` +

            encodeURIComponent(skill) +

            "&studentId=" +

            encodeURIComponent(studentId)

        )

        .then(response => {

            if (!response.ok) {

                throw new Error("Failed to load recommendations");

            }

            return response.json();

        })

        .then(data => {

            recommendationsList.innerHTML = "";

            if (data.recommendations.length === 0) {

                recommendationsList.innerHTML = `

                    <div class="recommendation-card">

                       <h3>Assessment Feedback</h3>

                        <p>No weak topics were identified from your answered questions in this assessment.</p>
                    </div>

                `;

                return;

            }

            data.recommendations.forEach(item => {

                const card = document.createElement("div");

                card.className = "recommendation-card";

                const heading = document.createElement("h3");

                heading.textContent = item.topic;

                const description = document.createElement("p");

                description.textContent = item.description;

                card.appendChild(heading);

                card.appendChild(description);

                recommendationsList.appendChild(card);

            });

        })

        .catch(error => {

            recommendationsList.innerHTML =

                "<p>Unable to load recommendations.</p>";

            console.error("Recommendation Error:", error);

        });

    }

}

/* =================================

   DASHBOARD WELCOME MESSAGE

================================= */

const welcomeMessage = document.getElementById("welcomeMessage");

if (welcomeMessage) {

    const studentName = localStorage.getItem("studentName");

    if (studentName) {

        welcomeMessage.textContent = "Welcome, " + studentName + "!";

    }

}

/* =================================

   LOAD SKILL PERFORMANCE

================================= */

const performanceChart =

    document.getElementById("performanceChart");

if (performanceChart) {

    const studentId = localStorage.getItem("studentId");

    fetch(

        `${BASE_URL}/performance?studentId=` +

        encodeURIComponent(studentId)

    )

    .then(response => {

        if (!response.ok) {

            throw new Error("Unable to load performance");

        }

        return response.json();

    })

    .then(data => {

        performanceChart.innerHTML = "";

        if (data.performance.length === 0) {

            performanceChart.textContent =

                "No assessment performance available yet.";

            return;

        }

        data.performance.forEach(item => {

            const percentage = Number(item.average_percentage);

            const card = document.createElement("div");

            card.style.margin = "20px 0";

            const heading = document.createElement("h3");

            heading.textContent =

                item.skill_name + " - " + percentage + "%";

            const barBackground = document.createElement("div");

            barBackground.style.width = "100%";

            barBackground.style.height = "18px";

            barBackground.style.backgroundColor = "#e5ddf5";

            barBackground.style.borderRadius = "10px";

            const bar = document.createElement("div");

            bar.style.width = percentage + "%";

            bar.style.height = "100%";

            bar.style.backgroundColor = "#7055b5";

            bar.style.borderRadius = "10px";

            barBackground.appendChild(bar);

            card.appendChild(heading);

            card.appendChild(barBackground);

            performanceChart.appendChild(card);

        });

    })

    .catch(error => {

        performanceChart.textContent =

            "Unable to load skill performance.";

        console.error("Performance Error:", error);

    });

}

/* =================================

   LOAD ASSESSMENT HISTORY

================================= */

const assessmentHistory =

    document.getElementById("assessmentHistory");

if (assessmentHistory) {

    const studentId = localStorage.getItem("studentId");

    fetch(

        `${BASE_URL}/history?studentId=` +

        encodeURIComponent(studentId)

    )

    .then(response => {

        if (!response.ok) {

            throw new Error("Unable to load assessment history");

        }

        return response.json();

    })

    .then(data => {

        assessmentHistory.innerHTML = "";

        if (data.history.length === 0) {

            assessmentHistory.innerHTML =

                "<p>No assessments completed yet. Start your first assessment!</p>";

            return;

        }

        document.getElementById("completedCount").textContent =

            data.history.length;

        data.history.forEach(item => {

            const card = document.createElement("div");

            card.className = "history-card";

            const heading = document.createElement("h3");

            heading.textContent = item.skill_name;

            const score = document.createElement("p");

            score.textContent =

                "Score: " + item.total_score +

                " / " + item.total_questions;

            const percentage = document.createElement("p");

            percentage.textContent =

                "Percentage: " + item.percentage + "%";

            const date = document.createElement("p");

            date.textContent =

                "Date: " + new Date(

                    item.assessment_date.replace(" ", "T")

                ).toLocaleString();

            const reviewButton = document.createElement("button");

                reviewButton.textContent = "Review Assessment";

                reviewButton.onclick = function() {

                    window.location.href =

                        "review.html?assessmentId=" +

                        encodeURIComponent(item.assessment_id);

                };

            card.appendChild(heading);

            card.appendChild(score);

            card.appendChild(percentage);

            card.appendChild(date);

            card.appendChild(reviewButton);

            assessmentHistory.appendChild(card);

        });

    })

    .catch(error => {

        assessmentHistory.textContent =

            "Unable to load assessment history.";

        console.error("History Error:", error);

    });

}

/* =================================

   LOGOUT FUNCTION

================================= */

function logout() {

    localStorage.removeItem("studentId");

    localStorage.removeItem("studentName");

    localStorage.removeItem("studentEmail");

    localStorage.removeItem("resultSkill");

    localStorage.removeItem("resultScore");

    localStorage.removeItem("resultTotal");

    localStorage.removeItem("resultPercentage");

    window.location.href = "login.html";

}

/* =================================

   LOAD ASSESSMENT REVIEW

================================= */

const reviewContainer =

    document.getElementById("reviewContainer");

if (reviewContainer) {

    const studentId = localStorage.getItem("studentId");

    const params = new URLSearchParams(window.location.search);

    const assessmentId = params.get("assessmentId");

    if (!studentId || !assessmentId) {

        reviewContainer.textContent =

            "Invalid assessment or student session.";

    } else {

        fetch(

            `${BASE_URL}/review?assessmentId=` +

            encodeURIComponent(assessmentId) +

            "&studentId=" +

            encodeURIComponent(studentId)

        )

        .then(response => {

            if (!response.ok) {

                throw new Error("Unable to load review");

            }

            return response.json();

        })

        .then(data => {

            reviewContainer.innerHTML = "";

            if (data.review.length === 0) {

                reviewContainer.textContent =

                    "No review details found.";

                return;

            }

            data.review.forEach((item, index) => {

                const card = document.createElement("div");

                card.className = "history-card";

                const question = document.createElement("h3");

                question.textContent =

                    "Question " + (index + 1) + ": " +

                    item.question;

                const options = {

                    A: item.option_a,

                    B: item.option_b,

                    C: item.option_c,

                    D: item.option_d

                };

                const selected = document.createElement("p");

                selected.textContent =

                    "Your Answer: " +

                    item.selected_option + " - " +

                    options[item.selected_option];

                const correct = document.createElement("p");

                correct.textContent =

                    "Correct Answer: " +

                    item.correct_option + " - " +

                    options[item.correct_option];

                const status = document.createElement("h3");

                if (item.is_correct) {

                    status.textContent = "Correct Answer!";

                    status.style.color = "green";

                } else {

                    status.textContent = "Incorrect Answer";

                    status.style.color = "red";

                }

                card.appendChild(question);

                card.appendChild(selected);

                card.appendChild(correct);

                card.appendChild(status);

                reviewContainer.appendChild(card);

            });

        })

        .catch(error => {

            reviewContainer.textContent =

                "Unable to load assessment review.";

            console.error("Review Error:", error);

        });

    }

}

// Change Password Functionality

const changePasswordForm =

    document.getElementById("changePasswordForm");

if (changePasswordForm) {

    changePasswordForm.addEventListener("submit", async function(event) {

        event.preventDefault();

        const studentId = localStorage.getItem("studentId");

        const currentPassword =

            document.getElementById("currentPassword").value;

        const newPassword =

            document.getElementById("newPassword").value;

        const confirmPassword =

            document.getElementById("confirmPassword").value;

        const message =

            document.getElementById("passwordMessage");

        if (!studentId) {

            message.style.color = "red";

            message.textContent = "Please log in again.";

            return;

        }

        if (newPassword !== confirmPassword) {

            message.style.color = "red";

            message.textContent = "New passwords do not match.";

            return;

        }

        if (newPassword.length < 8) {

            message.style.color = "red";

            message.textContent =

                "New password must contain at least 8 characters.";

            return;

        }

        const formData = new URLSearchParams();

        formData.append("studentId", studentId);

        formData.append("currentPassword", currentPassword);

        formData.append("newPassword", newPassword);

        try {

            const response = await fetch(

                `${BASE_URL}/change-password`,

                {

                    method: "POST",

                    headers: {

                        "Content-Type":

                            "application/x-www-form-urlencoded"

                    },

                    body: formData

                }

            );

            const result = await response.json();

            if (response.ok) {

                message.style.color = "green";

                message.textContent = result.message;

                changePasswordForm.reset();

                setTimeout(function() {

                    localStorage.clear();

                    window.location.href = "login.html";

                }, 2000);

            } else {

                message.style.color = "red";

                message.textContent = result.message;

            }

        } catch (error) {

            message.style.color = "red";

            message.textContent =

                "Unable to connect to the server.";

        }

    });

}

/* Progress Comparison */

if (typeof document !== "undefined") {

async function loadProgress() {

    const progressContainer =

        document.getElementById("progressContainer");

    if (!progressContainer) {

        return;

    }

    const studentId =

        localStorage.getItem("studentId");

    if (!studentId) {

        progressContainer.innerHTML =

            "<p>Please login to view your progress.</p>";

        return;

    }

    try {

        const response = await fetch(

            `${BASE_URL}/progress?studentId=${encodeURIComponent(studentId)}`

        );

        if (!response.ok) {

            throw new Error("Failed to fetch progress");

        }

        const data = await response.json();

        console.log("Progress Data:", data);

        

        progressContainer.innerHTML = "";

        if (!data.progress || data.progress.length === 0) {

            progressContainer.innerHTML =

                "<p>No assessment progress available.</p>";

            return;

        }

        data.progress.forEach(function(skill) {

            const card = document.createElement("div");

            card.className = "progress-card";

            let previousScore;

            let differenceText;

            let differenceClass;

            if (

                skill.previous_percentage === null ||

                skill.previous_percentage === undefined

            ) {

                previousScore = "--";

                differenceText = "First Assessment";

                differenceClass = "progress-new";

            } else {

                previousScore =

                    skill.previous_percentage + "%";

                const difference = skill.difference;

                if (difference > 0) {

                    differenceText =

                        "↑ " + Number(difference).toFixed(1) + "% Improvement";

                    differenceClass = "progress-improved";

                } else if (difference < 0) {

                    differenceText =

                        "↓ " + Math.abs(Number(difference)).toFixed(1) + "% Decline";

                    differenceClass = "progress-declined";

                } else {

                    differenceText = "No Change";

                    differenceClass = "progress-unchanged";

                }

            }

            card.innerHTML = `

                <h3></h3>

                <div class="progress-scores">

                    <div class="score-box">

                        <p>Previous Score</p>

                        <h2 class="previous-score"></h2>

                    </div>

                    <div class="score-box">

                        <p>Latest Score</p>

                        <h2 class="latest-score"></h2>

                    </div>

                </div>

                <div class="progress-difference"></div>

            `;

            card.querySelector("h3").textContent =

                skill.skill_name;

            card.querySelector(".previous-score").textContent =

                previousScore;

            card.querySelector(".latest-score").textContent =

                skill.latest_percentage + "%";

            const differenceElement =

                card.querySelector(".progress-difference");

            differenceElement.textContent = differenceText;

            differenceElement.classList.add(differenceClass);

            progressContainer.appendChild(card);

        });

    } catch (error) {

        console.error("Progress Error:", error);

        progressContainer.innerHTML =

            "<p>Unable to load progress.</p>";

    }

}

if (document.readyState === "loading") {

    document.addEventListener("DOMContentLoaded", loadProgress);

} else {

    loadProgress();

}

}

/* ==========================================
   TOPIC-WISE PERFORMANCE ANALYSIS
========================================== */

async function loadTopicPerformance(
    assessmentId,
    studentId
) {

    const container =
        document.getElementById("topicPerformanceList");

    if (!container) {
        return;
    }

    if (!assessmentId || !studentId) {

        container.textContent =
            "Complete a new assessment to view topic-wise performance.";

        return;
    }

    try {

        const response = await fetch(

            `${BASE_URL}/review` +
            "?assessmentId=" +
            encodeURIComponent(assessmentId) +
            "&studentId=" +
            encodeURIComponent(studentId)

        );

        if (!response.ok) {
            throw new Error(
                "Unable to load topic performance"
            );
        }

        const data = await response.json();

        container.innerHTML = "";

        if (!data.topicPerformance || data.topicPerformance.length === 0) {

            container.textContent =
                "No topic performance available.";

            return;
        }

        data.topicPerformance.forEach(function(item) {

            const percentage = Number(item.accuracy);

            const card = document.createElement("div");

            card.className = "topic-card";

            const header = document.createElement("div");

            header.className = "topic-header";

            const heading = document.createElement("h3");

            heading.textContent = item.topic;

            const score = document.createElement("span");

            score.className = "topic-score";

            score.textContent =
                item.correct_answers + " / " +
                item.total_questions + " (" +
                percentage.toFixed(0) + "%)";

            const progressBackground =
                document.createElement("div");

            progressBackground.className =
                "topic-progress-background";

            const progressFill =
                document.createElement("div");

            progressFill.className =
                "topic-progress-fill";

            progressFill.style.width =
                Math.max(0, Math.min(100, percentage)) + "%";

            const status = document.createElement("p");

            status.className = "topic-status";

            let color;

            if (percentage >= 80) {

                color = "#16a34a";

                status.textContent = "Strong";

            } else if (percentage >= 60) {

                color = "#d97706";

                status.textContent = "Average";

            } else {

                color = "#dc2626";

                status.textContent =
                    "Needs Improvement";

            }

            progressFill.style.backgroundColor = color;

            status.style.color = color;

            header.appendChild(heading);

            header.appendChild(score);

            progressBackground.appendChild(progressFill);

            card.appendChild(header);

            card.appendChild(progressBackground);

            card.appendChild(status);

            container.appendChild(card);

        });

    } catch (error) {

        container.textContent =
            "Unable to load topic performance.";

        console.error("Topic Performance Error:", error);

    }

}
