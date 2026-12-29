const ADMIN_API = `${BASE_URL}/admin`;

const loginForm =
    document.getElementById("adminLoginForm");

const loginMessage =
    document.getElementById("loginMessage");

const loginButton =
    document.getElementById("loginButton");

if (loginForm) {

    loginForm.addEventListener(
        "submit",
        async function(event) {

            event.preventDefault();

            const email = document
                .getElementById("adminEmail")
                .value.trim();

            const password = document
                .getElementById("adminPassword")
                .value;

            loginButton.disabled = true;
            loginButton.textContent = "Signing in...";

            loginMessage.textContent = "";

            try {

                const response = await fetch(
                    `${ADMIN_API}/login`,
                    {
                        method: "POST",

                        headers: {
                            "Content-Type":
                                "application/x-www-form-urlencoded"
                        },

                        body: new URLSearchParams({
                            email: email,
                            password: password
                        })
                    }
                );

                const result = await response.json();

                if (response.ok) {

                    localStorage.setItem(
                        "adminToken",
                        result.token
                    );

                    localStorage.setItem(
                        "adminName",
                        result.adminName
                    );

                    loginMessage.style.color = "#16a34a";

                    loginMessage.textContent =
                        "Login successful! Redirecting...";

                    window.location.href =
                        "admin-dashboard.html";

                } else {

                    loginMessage.style.color = "#dc2626";

                    loginMessage.textContent =
                        result.message;
                }

            } catch (error) {

                console.error(error);

                loginMessage.style.color = "#dc2626";

                loginMessage.textContent =
                    "Unable to connect to Admin Server.";

            } finally {

                loginButton.disabled = false;
                loginButton.textContent = "Sign In";
            }
        }
    );
}

// VERIFY ADMIN SESSION

async function verifyAdmin() {

    const token = localStorage.getItem("adminToken");

    if (!token) {

        window.location.href = "admin-login.html";
        return false;
    }

    try {

        const response = await fetch(
            `${ADMIN_API}/verify`,
            {
                headers: {
                    "Authorization": `Bearer ${token}`
                }
            }
        );

        if (!response.ok) {

            localStorage.removeItem("adminToken");
            localStorage.removeItem("adminName");

            window.location.href = "admin-login.html";

            return false;
        }

        return true;

    } catch (error) {

        console.error("Session verification failed", error);

        document.body.innerHTML =
            "<h2 style='text-align:center;margin-top:100px'>" +
            "Unable to connect to Admin Server." +
            "</h2>";

        return false;
    }
}

// LOGOUT

async function adminLogout() {

    const token = localStorage.getItem("adminToken");

    try {

        await fetch(`${ADMIN_API}/logout`, {

            method: "POST",

            headers: {
                "Authorization": `Bearer ${token}`
            }

        });

    } catch (error) {

        console.error(error);
    }

    localStorage.removeItem("adminToken");
    localStorage.removeItem("adminName");

    window.location.href = "admin-login.html";
}

// ADMIN DASHBOARD STATISTICS

async function loadDashboardStats() {

    const message = document.getElementById("dashboardMessage");

    try {

        const response = await fetch(`${ADMIN_API}/stats`, {
            headers: {
                "Authorization":
                    `Bearer ${localStorage.getItem("adminToken")}`
            }
        });

        if (response.status === 401) {
            await verifyAdmin();
            return;
        }

        if (!response.ok) {
            throw new Error("Failed to load statistics");
        }

        const data = await response.json();

        document.getElementById("totalStudents").textContent =
            data.totalStudents;

        document.getElementById("totalAssessments").textContent =
            data.totalAssessments;

        document.getElementById("totalQuestions").textContent =
            data.totalQuestions;

        document.getElementById("averageScore").textContent =
            Number(data.averageScore).toFixed(2) + "%";

        message.textContent = "";

    } catch (error) {

        console.error(error);
        message.textContent =
            "Unable to load dashboard statistics.";
    }
}

// RUN ONLY ON ADMIN DASHBOARD

if (document.getElementById("totalStudents")) {

    (async function initializeDashboard() {

        const isValid = await verifyAdmin();

        if (!isValid) return;

        document.getElementById("adminName").textContent =
            localStorage.getItem("adminName") || "Admin";

        await loadDashboardStats();

    })();
}

// ADMIN QUESTION MANAGEMENT

async function loadAdminQuestions(skill = "all") {

    const tableBody =
        document.getElementById("questionsTableBody");

    const token =
        localStorage.getItem("adminToken");

    tableBody.innerHTML =
        '<tr><td colspan="7">Loading questions...</td></tr>';

    try {

        const response = await fetch(
            `${ADMIN_API}/questions?skill=${encodeURIComponent(skill)}`,
            {
                headers: {
                    "Authorization": `Bearer ${token}`
                }
            }
        );

        if (skill !== document.getElementById("skillFilter").value) {
            return;
        }

        if (response.status === 401) {

            localStorage.removeItem("adminToken");
            localStorage.removeItem("adminName");

            window.location.href = "admin-login.html";

            return;
        }

        if (!response.ok) {

            throw new Error("Failed to load questions");
        }

        const data = await response.json();

        tableBody.replaceChildren();

        if (data.questions.length === 0) {

            tableBody.innerHTML =
                '<tr><td colspan="7">No questions found.</td></tr>';

            return;
        }

        data.questions.forEach(function(question, index) {

            const row = document.createElement("tr");

            const values = [
                index + 1,
                question.questionId,
                question.skill,
                question.question,
                question.topic,
                question.difficulty
            ];

            values.forEach(function(value) {

                const cell = document.createElement("td");

                cell.textContent = value ?? "-";

                row.appendChild(cell);
            });


            // ACTION BUTTONS

            const actionCell =
                document.createElement("td");


            // EDIT BUTTON

            const editButton =
                document.createElement("button");

            editButton.textContent = "Edit";

            editButton.className = "edit-question-btn";

            editButton.addEventListener(
                "click",
                function() {

                    editQuestion(question.questionId);
                }
            );


            // DELETE BUTTON

            const deleteButton =
                document.createElement("button");

            deleteButton.textContent = "Delete";

            deleteButton.className = "delete-question-btn";

            deleteButton.addEventListener(
                "click",
                function() {

                    deleteQuestion(question.questionId);
                }
            );


            actionCell.appendChild(editButton);

            actionCell.appendChild(deleteButton);

            row.appendChild(actionCell);

            tableBody.appendChild(row);
        });

    } catch (error) {

        console.error("Questions error:", error);

        if (skill !== document.getElementById("skillFilter").value) {
            return;
        }

        tableBody.innerHTML =
            '<tr><td colspan="7" style="color:red">' +
            'Unable to load questions. Check Admin Server.' +
            '</td></tr>';
    }
}


// INITIALIZE QUESTIONS PAGE

if (document.getElementById("questionsTableBody")) {

    (async function initializeQuestionsPage() {

        const isValid = await verifyAdmin();

        if (!isValid) return;

        const skillFilter =
            document.getElementById("skillFilter");

        // Load all questions initially.

        await loadAdminQuestions(skillFilter.value);

        // Load questions when skill changes.

        skillFilter.addEventListener(
            "change",
            function() {

                loadAdminQuestions(this.value);
            }
        );

    })();
}

// ADD QUESTION

const questionFormContainer =
    document.getElementById("questionFormContainer");

const addQuestionForm =
    document.getElementById("addQuestionForm");

const addQuestionBtn =
    document.getElementById("addQuestionBtn");

const cancelQuestionBtn =
    document.getElementById("cancelQuestionBtn");

const questionFormMessage =
    document.getElementById("questionFormMessage");

const saveQuestionBtn =
    document.getElementById("saveQuestionBtn");

const questionFormTitle =
    document.getElementById("questionFormTitle");

let editingQuestionId = null;
if (addQuestionForm) {

    // OPEN ADD QUESTION FORM

    addQuestionBtn.addEventListener(
        "click",
        function() {

            editingQuestionId = null;

            addQuestionForm.reset();

            questionFormTitle.textContent =
                "Add New Question";

            saveQuestionBtn.textContent =
                "Save Question";

            questionFormMessage.textContent = "";

            questionFormContainer.hidden = false;

            questionFormContainer.scrollIntoView({
                behavior: "smooth"
            });
        }
    );


    // CANCEL FORM

    cancelQuestionBtn.addEventListener(
        "click",
        function() {

            editingQuestionId = null;

            questionFormContainer.hidden = true;

            addQuestionForm.reset();

            questionFormMessage.textContent = "";
        }
    );


    // ADD OR UPDATE QUESTION

    addQuestionForm.addEventListener(
        "submit",
        async function(event) {

            event.preventDefault();

            const isEditing =
                editingQuestionId !== null;

            saveQuestionBtn.disabled = true;

            saveQuestionBtn.textContent =
                isEditing ? "Updating..." : "Saving...";

            questionFormMessage.textContent = "";

            try {

                const formData =
                    new URLSearchParams(
                        new FormData(addQuestionForm)
                    );

                const url = isEditing
                    ? `${ADMIN_API}/questions/${editingQuestionId}`
                    : `${ADMIN_API}/questions`;

                const method = isEditing
                    ? "PUT"
                    : "POST";

                const response = await fetch(
                    url,
                    {
                        method: method,

                        headers: {

                            "Content-Type":
                                "application/x-www-form-urlencoded",

                            "Authorization":
                                `Bearer ${localStorage.getItem("adminToken")}`
                        },

                        body: formData
                    }
                );

                const result = await response.json();

                if (response.status === 401) {

                    localStorage.removeItem("adminToken");

                    localStorage.removeItem("adminName");

                    window.location.href =
                        "admin-login.html";

                    return;
                }

                if (!response.ok) {

                    throw new Error(
                        result.message || "Operation failed"
                    );
                }

                // SUCCESS

                alert(
                    isEditing
                    ? "Question updated successfully!"
                    : "Question added successfully! ID: "
                        + result.questionId
                );

                editingQuestionId = null;

                addQuestionForm.reset();

                questionFormContainer.hidden = true;

                questionFormTitle.textContent =
                    "Add New Question";

                await loadAdminQuestions(
                    document.getElementById("skillFilter").value
                );

            } catch (error) {

                console.error(error);

                questionFormMessage.style.color = "red";

                questionFormMessage.textContent =
                    error.message || "Unable to save question.";

            } finally {

                saveQuestionBtn.disabled = false;

                saveQuestionBtn.textContent =
                    editingQuestionId !== null
                    ? "Update Question"
                    : "Save Question";
            }
        }
    );
}


// EDIT QUESTION

async function editQuestion(questionId) {

    const token = localStorage.getItem("adminToken");

    try {

        const response = await fetch(
            `${ADMIN_API}/questions/${questionId}`,
            {
                headers: {
                    "Authorization": "Bearer " + token
                }
            }
        );

        const data = await response.json();

        console.log("Edit question response:", data);
        console.log(JSON.stringify(data, null, 2));
        if (!response.ok) {
            alert(data.message || "Failed to load question");
            return;
        }

        const question =
            typeof data.question === "object" &&
            data.question !== null
                ? data.question
                : data;

        editingQuestionId = questionId;

        questionFormContainer.style.display = "block";

        questionFormTitle.textContent = "Edit Question";

        saveQuestionBtn.textContent = "Update Question";

        addQuestionForm.elements["skill"].value =
            question.skill || "";

        addQuestionForm.elements["question"].value =
            question.question || "";

        addQuestionForm.elements["optionA"].value =
            question.optionA || "";

        addQuestionForm.elements["optionB"].value =
            question.optionB || "";

        addQuestionForm.elements["optionC"].value =
            question.optionC || "";

        addQuestionForm.elements["optionD"].value =
            question.optionD || "";

        addQuestionForm.elements["correctOption"].value =
            question.correctOption || "";

        addQuestionForm.elements["topic"].value =
            question.topic || "";

        addQuestionForm.elements["difficulty"].value =
            question.difficulty || "";

        questionFormMessage.textContent = "";

        questionFormContainer.scrollIntoView({
            behavior: "smooth"
        });

    } catch (error) {

        console.error(error);

        alert("Error loading question");

    }

}

// DELETE QUESTION

async function deleteQuestion(questionId) {

    const confirmation = confirm(
        "Are you sure you want to delete Question ID "
        + questionId + "?"
    );

    if (!confirmation) {
        return;
    }

    try {

        const response = await fetch(
            `${ADMIN_API}/questions/${questionId}`,
            {
                method: "DELETE",

                headers: {

                    "Authorization":
                        `Bearer ${localStorage.getItem("adminToken")}`
                }
            }
        );

        const result = await response.json();

        if (response.status === 401) {

            localStorage.removeItem("adminToken");

            localStorage.removeItem("adminName");

            window.location.href = "admin-login.html";

            return;
        }

        if (!response.ok) {

            throw new Error(result.message);
        }

        alert("Question deleted successfully!");

        // Close edit form if deleted question was open.

        if (editingQuestionId === questionId) {

            editingQuestionId = null;

            addQuestionForm.reset();

            questionFormContainer.hidden = true;
        }

        // Refresh questions

        await loadAdminQuestions(
            document.getElementById("skillFilter").value
        );

    } catch (error) {

        console.error(error);

        alert(
            error.message || "Unable to delete question."
        );
    }
}
// ==========================================
// MANAGE STUDENTS
// ==========================================

let adminStudents = [];


// LOAD ALL REGISTERED STUDENTS

async function loadAdminStudents() {

    const tableBody =
        document.getElementById(
            "studentsTableBody"
        );

    const totalElement =
        document.getElementById(
            "totalRegisteredStudents"
        );

    const countElement =
        document.getElementById(
            "studentsCount"
        );

    const message =
        document.getElementById(
            "studentsMessage"
        );

    if (!tableBody) return;

    tableBody.innerHTML =
        '<tr><td colspan="6">' +
        'Loading students...' +
        '</td></tr>';

    message.textContent = "";

    try {

        const response = await fetch(
            `${ADMIN_API}/students`,
            {
                headers: {

                    "Authorization":
                        `Bearer ${localStorage.getItem("adminToken")}`
                }
            }
        );

        // SESSION EXPIRED

        if (response.status === 401) {

            localStorage.removeItem(
                "adminToken"
            );

            localStorage.removeItem(
                "adminName"
            );

            window.location.href =
                "admin-login.html";

            return;
        }

        const data =
            await response.json();

        if (!response.ok) {

            throw new Error(
                data.message ||
                "Failed to load students"
            );
        }

        // SAVE STUDENTS FOR SEARCH

        adminStudents = data.students;

        totalElement.textContent =
            data.totalStudents;

        countElement.textContent =
            data.totalStudents +
            " registered student(s)";

        renderAdminStudents(
            adminStudents
        );

    } catch (error) {

        console.error(
            "Students error:",
            error
        );

        totalElement.textContent = "-";

        countElement.textContent =
            "Unable to load students";

        tableBody.innerHTML =
            '<tr><td colspan="6">' +
            'Unable to load students. ' +
            'Check Admin Server.' +
            '</td></tr>';

        message.style.color = "#dc2626";

        message.textContent =
            error.message;
    }
}


// ==========================================
// DISPLAY STUDENTS IN TABLE
// ==========================================

function renderAdminStudents(students) {

    const tableBody =
        document.getElementById(
            "studentsTableBody"
        );

    const countElement =
        document.getElementById(
            "studentsCount"
        );

    tableBody.replaceChildren();

    if (students.length === 0) {

        const row =
            document.createElement("tr");

        const cell =
            document.createElement("td");

        cell.colSpan = 6;

        cell.textContent =
            adminStudents.length === 0
                ? "No registered students found."
                : "No matching students found.";

        row.appendChild(cell);

        tableBody.appendChild(row);

        countElement.textContent =
            "Showing 0 students";

        return;
    }

    countElement.textContent =
        "Showing " +
        students.length +
        " of " +
        adminStudents.length +
        " students";

    students.forEach(
        function(student, index) {

            const row =
                document.createElement("tr");

            const values = [

                index + 1,

                student.studentId,

                student.name,

                student.email,

                student.totalAssessments
            ];

            values.forEach(
                function(value) {

                    const cell =
                        document.createElement("td");

                    cell.textContent =
                        value ?? "-";

                    row.appendChild(cell);
                }
            );


            // DELETE BUTTON

            const actionCell =
                document.createElement("td");

            const deleteButton =
                document.createElement("button");

            deleteButton.textContent =
                "Delete";

            deleteButton.className =
                "delete-student-btn";

            deleteButton.type = "button";

            // PROTECT STUDENTS WITH HISTORY

            if (student.totalAssessments > 0) {

                deleteButton.disabled = true;

                deleteButton.title =
                    "This student has assessment history.";

            } else {

                deleteButton.addEventListener(
                    "click",
                    function() {

                        deleteAdminStudent(
                            student.studentId,
                            student.name
                        );
                    }
                );
            }

            actionCell.appendChild(
                deleteButton
            );

            row.appendChild(
                actionCell
            );

            tableBody.appendChild(
                row
            );
        }
    );
}


// ==========================================
// SEARCH STUDENTS
// ==========================================

const studentSearch =
    document.getElementById(
        "studentSearch"
    );

if (studentSearch) {

    studentSearch.addEventListener(
        "input",
        function() {

            const searchValue =
                this.value
                    .trim()
                    .toLowerCase();

            const filteredStudents =
                adminStudents.filter(
                    function(student) {

                        return (
                            String(student.studentId)
                                .toLowerCase()
                                .includes(searchValue)

                            ||

                            String(student.name || "")
                                .toLowerCase()
                                .includes(searchValue)

                            ||

                            String(student.email || "")
                                .toLowerCase()
                                .includes(searchValue)
                        );
                    }
                );

            renderAdminStudents(
                filteredStudents
            );
        }
    );
}


// ==========================================
// DELETE STUDENT
// ==========================================

async function deleteAdminStudent(
        studentId,
        studentName) {

    const confirmation = confirm(

        "Are you sure you want to delete this student?\n\n" +

        "Student ID: " + studentId + "\n" +

        "Name: " + studentName
    );

    if (!confirmation) return;

    try {

        const response = await fetch(

            `${ADMIN_API}/students/${studentId}`,

            {

                method: "DELETE",

                headers: {

                    "Authorization":
                        `Bearer ${localStorage.getItem("adminToken")}`
                }
            }
        );

        const result =
            await response.json();

        if (response.status === 401) {

            localStorage.removeItem(
                "adminToken"
            );

            localStorage.removeItem(
                "adminName"
            );

            window.location.href =
                "admin-login.html";

            return;
        }

        if (!response.ok) {

            throw new Error(
                result.message ||
                "Failed to delete student"
            );
        }

        alert(result.message);

        // REFRESH STUDENT TABLE

        await loadAdminStudents();

        // KEEP CURRENT SEARCH ACTIVE

        if (studentSearch) {

            studentSearch.dispatchEvent(
                new Event("input")
            );
        }

    } catch (error) {

        console.error(error);

        alert(
            error.message ||
            "Unable to delete student."
        );
    }
}


// ==========================================
// INITIALIZE MANAGE STUDENTS PAGE
// ==========================================

if (document.getElementById(
        "studentsTableBody")) {

    (async function initializeStudentsPage() {

        const isValid =
            await verifyAdmin();

        if (!isValid) return;

        await loadAdminStudents();

    })();
}
// =====================================
// ADMIN ASSESSMENT PERFORMANCE
// =====================================

let adminPerformance = [];

async function loadAdminPerformance() {

    const tableBody =
        document.getElementById("performanceTableBody");

    const message =
        document.getElementById("performanceMessage");

    const token =
        localStorage.getItem("adminToken");

    try {

        const response = await fetch(
            `${ADMIN_API}/performance`,
            {
                headers: {
                    "Authorization": "Bearer " + token
                }
            }
        );

        const data = await response.json();

        if (response.status === 401) {

            localStorage.removeItem("adminToken");

            window.location.href = "admin-login.html";
            return;
        }

        if (!response.ok) {
            throw new Error(
                data.message || "Failed to load performance"
            );
        }

        adminPerformance = data.performance || [];

        document.getElementById(
            "totalPerformance"
        ).textContent = data.totalResults || 0;

        message.textContent = "";

        filterAdminPerformance();

    } catch (error) {

        tableBody.innerHTML = "";

        const row = document.createElement("tr");
        const cell = document.createElement("td");

        cell.colSpan = 8;
        cell.textContent = "Unable to load performance.";

        row.appendChild(cell);
        tableBody.appendChild(row);

        message.textContent = error.message;
    }
}


// FILTER AND SEARCH

function filterAdminPerformance() {

    const search =
        document.getElementById("performanceSearch")
            .value.trim().toLowerCase();

    const skill =
        document.getElementById("performanceSkillFilter")
            .value;

    const filtered = adminPerformance.filter(item => {

        const matchesSearch =
            item.studentName.toLowerCase().includes(search) ||
            String(item.studentId).includes(search);

        const matchesSkill =
            skill === "all" || item.skill === skill;

        return matchesSearch && matchesSkill;
    });

    displayAdminPerformance(filtered);
}


// DISPLAY PERFORMANCE

function displayAdminPerformance(records) {

    const tableBody =
        document.getElementById("performanceTableBody");

    const count =
        document.getElementById("performanceCount");

    tableBody.innerHTML = "";

    if (records.length === 0) {

        const row = document.createElement("tr");
        const cell = document.createElement("td");

        cell.colSpan = 8;
        cell.textContent = "No assessment results found.";

        row.appendChild(cell);
        tableBody.appendChild(row);

        count.textContent = "Showing 0 results";
        return;
    }

    records.forEach((item, index) => {

        const row = document.createElement("tr");

        const values = [
            index + 1,
            item.assessmentId,
            item.studentId,
            item.studentName,
            item.skill,
            item.score + " / " + item.totalQuestions,
            Number(item.percentage).toFixed(2) + "%",
            item.date
        ];

        values.forEach(value => {

            const cell = document.createElement("td");

            cell.textContent = value;

            row.appendChild(cell);
        });

        tableBody.appendChild(row);
    });

    count.textContent =
        "Showing " + records.length + " of " +
        adminPerformance.length + " results";
}


// INITIALIZE PERFORMANCE PAGE

const performanceTable =
    document.getElementById("performanceTableBody");

if (performanceTable) {

    document.getElementById("performanceSearch")
        .addEventListener("input", filterAdminPerformance);

    document.getElementById("performanceSkillFilter")
        .addEventListener("change", filterAdminPerformance);

    verifyAdmin().then(valid => {

        if (valid) {
            loadAdminPerformance();
        }
    });
}
