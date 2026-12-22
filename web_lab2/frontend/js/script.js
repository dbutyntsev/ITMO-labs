"use strict";

const form = document.getElementById("point-form");
const yInput = document.getElementById("y");
const errorBox = document.getElementById("error-box");
const resultsBody = document.getElementById("results-body");
const clearBtn = document.getElementById("clear-btn");
const submitBtn = form.querySelector('button[type="submit"]');
const xButtons = document.querySelectorAll(".x-btn");
const rChecks = document.querySelectorAll('input[name="r"]');
const canvas = document.getElementById("graph");
const ctx = canvas.getContext("2d");
const API = "fcgi-bin/check";
let selectedX = null;
let results = [];
let busy = false;

xButtons.forEach(function (button) {
    button.addEventListener("click", function () {
        selectedX = Number(button.dataset.x);
        sessionStorage.setItem("selectedX", selectedX);
        xButtons.forEach(function (b) {
            b.classList.toggle("selected", b === button);
            b.setAttribute("aria-pressed", String(b === button));
        });
        errorBox.textContent = "";
    });
});

function getSelectedR() {
    const checked = document.querySelectorAll('input[name="r"]:checked');
    return checked.length === 1 ? Number(checked[0].value) : null;
}

function validateX(x) {
    return Number.isInteger(x) && x >= -3 && x <= 5 ? null : "Выберите X от -3 до 5.";
}

function validateY(text) {
    if (!/^[+-]?\d+(\.\d+)?$/.test(text) || text.length > 128) {
        return "Введите Y числом (не более 128 символов).";
    }
    // Проверяем точный десятичный диапазон без округления на границах.
    const negative = text.startsWith("-");
    const integer = Number(text.replace(/^[+-]/, "").split(".")[0]);
    if (!Number.isFinite(Number(text)) || (negative ? integer >= 3 : integer >= 5)) {
        return "Y должен быть больше -3 и меньше 5.";
    }
    return null;
}

function validateR(r) {
    return [1, 1.5, 2, 2.5, 3].includes(r) ? null : "Выберите ровно один R.";
}

// AJAX: данные отправляются в строке GET-запроса, ответ — JSON.
async function request(action, params = {}) {
    const query = new URLSearchParams({action, ...params});
    const response = await fetch(API + "?" + query, {
        method: "GET", cache: "no-store", credentials: "same-origin",
        headers: {Accept: "application/json"}
    });
    const data = await response.json();
    if (!response.ok || !data.ok) {
        throw new Error(data.error || "Ошибка HTTP: " + response.status);
    }
    results = data.results;
    showAllRows();
    drawGraph();
}

async function run(action, params) {
    if (busy) return;
    busy = true;
    submitBtn.disabled = clearBtn.disabled = true;
    errorBox.textContent = "";
    try {
        await request(action, params);
    } catch (e) {
        errorBox.textContent = "Ошибка запроса: " + e.message;
    } finally {
        busy = false;
        submitBtn.disabled = clearBtn.disabled = false;
    }
}

form.addEventListener("submit", function (event) {
    event.preventDefault();
    const y = yInput.value.trim().replace(",", ".");
    const r = getSelectedR();
    const error = validateX(selectedX) || validateY(y) || validateR(r);
    if (error) {
        errorBox.textContent = error;
        return;
    }
    run("check", {x: selectedX, y: y, r: r});
});

function addRow(result) {
    const row = document.createElement("tr");
    const cells = [result.x, result.y, result.r, result.hit ? "Да" : "Нет",
        new Date(result.time).toLocaleString("ru-RU"), (result.elapsedNs / 1000).toFixed(3)];
    cells.forEach(function (value) {
        const cell = document.createElement("td");
        cell.textContent = value;
        row.appendChild(cell);
    });
    resultsBody.prepend(row);
}

function showAllRows() {
    resultsBody.textContent = "";
    results.forEach(addRow);
}

// canvas
const W = canvas.width;
const H = canvas.height;
const CX = W / 2;
const CY = H / 2;
const R_PX = 150;

// Перевод математических координат в пиксели холста.
function toPixelX(x, r) {
    return CX + (x / r) * R_PX;
}
function toPixelY(y, r) {
    return CY - (y / r) * R_PX;
}

function drawArea() {
    ctx.fillStyle = "#3399ff";
    // I: четверть круга радиуса R.
    ctx.beginPath();
    ctx.moveTo(CX, CY);
    ctx.arc(CX, CY, R_PX, -Math.PI / 2, 0);
    ctx.closePath();
    ctx.fill();
    // II: треугольник (-R, 0), (0, R/2), (0, 0).
    ctx.beginPath();
    ctx.moveTo(CX, CY);
    ctx.lineTo(CX - R_PX, CY);
    ctx.lineTo(CX, CY - R_PX / 2);
    ctx.closePath();
    ctx.fill();
    // IV: прямоугольник шириной R/2 и высотой R.
    ctx.fillRect(CX, CY, R_PX / 2, R_PX);
}

function drawAxes(r) {
    ctx.strokeStyle = "#000000";
    ctx.fillStyle = "#000000";
    ctx.lineWidth = 1;
    ctx.font = "13px Arial";

    // ось X со стрелкой
    ctx.beginPath();
    ctx.moveTo(10, CY);
    ctx.lineTo(W - 10, CY);
    ctx.lineTo(W - 18, CY - 5);
    ctx.moveTo(W - 10, CY);
    ctx.lineTo(W - 18, CY + 5);
    ctx.stroke();
    ctx.fillText("x", W - 18, CY - 10);

    // ось Y со стрелкой
    ctx.beginPath();
    ctx.moveTo(CX, H - 10);
    ctx.lineTo(CX, 10);
    ctx.lineTo(CX - 5, 18);
    ctx.moveTo(CX, 10);
    ctx.lineTo(CX + 5, 18);
    ctx.stroke();
    ctx.fillText("y", CX + 10, 18);

    // подписи делений: буквы, если R не выбран, иначе числа
    const full = r === null ? "R" : String(r);
    const half = r === null ? "R/2" : String(r / 2);
    const ticks = [
        [-1, "-" + full],
        [-0.5, "-" + half],
        [0.5, half],
        [1, full]
    ];

    ticks.forEach(function (tick) {
        const k = tick[0];
        const label = tick[1];
        const px = CX + k * R_PX;
        const py = CY - k * R_PX;

        // деление на оси X
        ctx.beginPath();
        ctx.moveTo(px, CY - 4);
        ctx.lineTo(px, CY + 4);
        ctx.stroke();
        ctx.fillText(label, px - 10, CY - 8);

        // деление на оси Y
        ctx.beginPath();
        ctx.moveTo(CX - 4, py);
        ctx.lineTo(CX + 4, py);
        ctx.stroke();
        ctx.fillText(label, CX + 8, py + 4);
    });
}

function drawPoint(result) {
    ctx.beginPath();
    ctx.arc(toPixelX(result.x, result.r), toPixelY(parseFloat(result.y), result.r), 4, 0, 2 * Math.PI);
    ctx.fillStyle = result.hit ? "#1a7f37" : "#c0262d";   // зелёная — попала, красная — нет
    ctx.fill();
}

// Полная перерисовка: очистить, нарисовать область, оси и точки текущего R
function drawGraph() {
    const r = getSelectedR();

    ctx.clearRect(0, 0, W, H);
    drawArea();
    drawAxes(r);

    if (r !== null) {
        results
            .filter(function (result) { return result.r === r; })
            .forEach(drawPoint);
    }
}

// Checkbox по заданию, но выбирается один радиус для одной проверки.
rChecks.forEach(function (check) {
    check.addEventListener("change", function () {
        if (check.checked) {
            rChecks.forEach(function (other) {
                if (other !== check) other.checked = false;
            });
        }
        errorBox.textContent = "";
        drawGraph();
    });
});

clearBtn.addEventListener("click", function () {
    if (confirm("Удалить все результаты проверок?")) run("clear");
});

drawGraph();
run("history");

const savedX = sessionStorage.getItem("selectedX");

if (savedX !== null) {
    xButtons.forEach(function (button) {
        if (button.dataset.x === savedX) {
            button.click();
        }
    });
}
