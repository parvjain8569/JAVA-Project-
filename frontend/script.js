let currentUser = null;
let isEyeClosed = false;
let beneficiariesList = [];
let latestTransactions = [];
let confirmCallback = null;

window.onload = () => {
    setAuthTab('login');
};

function formatCurrency(val) {
    return '₹' + Number(val || 0).toLocaleString('en-IN', {
        minimumFractionDigits: 2,
        maximumFractionDigits: 2
    });
}

function setAuthTab(tab) {
    const forms = { login: 'loginForm', register: 'registerForm', forgot: 'forgotForm' };
    Object.keys(forms).forEach((key) => {
        document.getElementById(forms[key]).style.display = key === tab ? 'flex' : 'none';
    });
    document.getElementById('btnTabLogin').className = tab === 'login' ? 'tab-active' : '';
    document.getElementById('btnTabRegister').className = tab === 'register' ? 'tab-active' : '';
}

function checkType() {
    const isCurrent = document.getElementById('regType').value === 'CURRENT';
    document.getElementById('odDiv').style.display = isCurrent ? 'block' : 'none';
    const balInput = document.getElementById('regBal');
    balInput.min = isCurrent ? '0' : '1000';
    balInput.placeholder = isCurrent ? '0' : '1000';
}

function showMsg(message, isError = false) {
    const box = document.getElementById('msgBox');
    box.textContent = message;
    box.className = 'notice ' + (isError ? 'msgError' : 'msgSuccess');
    box.style.display = 'block';
    window.clearTimeout(showMsg.timer);
    showMsg.timer = window.setTimeout(() => {
        box.style.display = 'none';
    }, 4500);
}

async function request(url, payload) {
    const response = await fetch(url, {
        method: payload ? 'POST' : 'GET',
        headers: payload ? { 'Content-Type': 'application/json' } : {},
        body: payload ? JSON.stringify(payload) : undefined
    });
    const data = await response.json();
    if (!response.ok || data.success === false) {
        throw new Error(data.message || data.error || 'Request could not be completed.');
    }
    return data;
}

function openConfirmModal(title, message, confirmText, isDanger, onConfirm) {
    document.getElementById('confirmTitle').textContent = title;
    document.getElementById('confirmMessage').textContent = message;
    const okBtn = document.getElementById('confirmOkBtn');
    okBtn.textContent = confirmText;
    okBtn.className = isDanger ? 'button button-danger' : 'button button-primary';
    confirmCallback = onConfirm;
    document.getElementById('confirmModal').style.display = 'flex';
}

function closeConfirmModal(confirmed) {
    document.getElementById('confirmModal').style.display = 'none';
    const cb = confirmCallback;
    confirmCallback = null;
    if (confirmed && cb) {
        cb();
    }
}

async function handleRegister(event) {
    event.preventDefault();
    const form = event.target;
    const name = document.getElementById('regName').value.trim();
    const email = document.getElementById('regEmail').value.trim();
    const pin = document.getElementById('regPin').value.trim();
    const type = document.getElementById('regType').value;
    const balance = Number(document.getElementById('regBal').value);
    const limit = Number(document.getElementById('regOd').value || 0);

    if (!/^\d{4,6}$/.test(pin)) {
        showMsg('Please choose a 4 to 6 digit PIN.', true);
        return;
    }

    try {
        const created = await request('/api/create-account', { name, email, pin, type, balance, limit });
        showMsg('Your ApexBank account is ready. Account number: ' + created.accNo);
        const user = await request('/api/login', { accNo: created.accNo, pin });
        currentUser = user;
        currentUser.pin = pin;
        form.reset();
        await loadDashboard();
    } catch (error) {
        showMsg(error.message, true);
    }
}

async function handleLogin(event) {
    event.preventDefault();
    const accNo = document.getElementById('loginAcc').value.trim().toUpperCase();
    const pin = document.getElementById('loginPin').value.trim();

    try {
        const data = await request('/api/login', { accNo, pin });
        currentUser = data;
        currentUser.pin = pin;
        showMsg('Welcome back, ' + data.name + '.');
        await loadDashboard();
    } catch (error) {
        showMsg(error.message, true);
    }
}

async function handleForgot(event) {
    event.preventDefault();
    const form = event.target;
    const accNo = document.getElementById('forgotAcc').value.trim().toUpperCase();
    const email = document.getElementById('forgotEmail').value.trim();
    const newPin = document.getElementById('forgotNewPin').value.trim();

    try {
        await request('/api/reset-pin', { accNo, email, newPin });
        showMsg('PIN updated. You can now sign in.');
        form.reset();
        setAuthTab('login');
        document.getElementById('loginAcc').value = accNo;
    } catch (error) {
        showMsg(error.message, true);
    }
}

async function loadDashboard() {
    document.getElementById('authSection').style.display = 'none';
    document.getElementById('userDashboard').style.display = 'block';
    document.getElementById('logoutBtn').style.display = 'inline-flex';
    document.getElementById('navAccNo').textContent = currentUser.accNo;
    updateUI();
    await fetchBeneficiaries();
    showSection('dashboard');
}

function updateUI() {
    document.getElementById('dashName').textContent = currentUser.name;
    document.getElementById('dashAccNo').textContent = currentUser.accNo;
    document.getElementById('dashType').textContent = currentUser.type;
    document.getElementById('dashBal').textContent = formatCurrency(currentUser.balance);
    document.getElementById('accountHolder').textContent = currentUser.name;
    document.getElementById('accountNumber').textContent = currentUser.accNo;
    document.getElementById('accountEmail').textContent = currentUser.email;

    if (currentUser.type === 'CURRENT') {
        document.getElementById('accountTypeChip').textContent = 'Current account';
        document.getElementById('accountExtraLabel').textContent = 'Overdraft limit';
        document.getElementById('accountExtraValue').textContent = formatCurrency(currentUser.limit || 0);
    } else {
        document.getElementById('accountTypeChip').textContent = 'Savings account';
        document.getElementById('accountExtraLabel').textContent = 'Annual interest (4%)';
        document.getElementById('accountExtraValue').textContent = formatCurrency(currentUser.interest || 0);
    }

    document.getElementById('setProfileName').value = currentUser.name;
    document.getElementById('setProfileEmail').value = currentUser.email;

    if (isEyeClosed) {
        document.getElementById('dashBal').classList.add('masked');
    }
}

async function fetchAnalytics() {
    if (!currentUser) return;
    try {
        const stats = await request('/api/analytics', { accNo: currentUser.accNo, pin: currentUser.pin });
        document.getElementById('statDeposited').textContent = formatCurrency(stats.totalDeposited);
        document.getElementById('statWithdrawn').textContent = formatCurrency(stats.totalWithdrawn);
        document.getElementById('statAverage').textContent = formatCurrency(stats.averageAmount);
        document.getElementById('statHighest').textContent = formatCurrency(stats.highestAmount);
        document.getElementById('statTxnCount').textContent = stats.transactionCount + ' transaction(s)';
    } catch (e) { }
}

function showSection(section) {
    const sections = ['dashboard', 'deposit', 'withdraw', 'transfer', 'passbook', 'beneficiaries', 'settings'];
    sections.forEach((name) => {
        const element = document.getElementById('sec-' + name);
        if (element) {
            element.style.display = name === section ? 'block' : 'none';
        }
    });

    document.querySelectorAll('.side-link').forEach((button) => {
        button.classList.toggle('active', button.getAttribute('data-section') === section);
    });

    if (section === 'dashboard') fetchAnalytics();
    if (section === 'passbook') fetchPassbook();
    if (section === 'beneficiaries') fetchBeneficiaries();
    if (section === 'settings' && currentUser) {
        document.getElementById('setProfileName').value = currentUser.name;
        document.getElementById('setProfileEmail').value = currentUser.email;
    }
}

function toggleEye() {
    isEyeClosed = !isEyeClosed;
    document.getElementById('dashBal').classList.toggle('masked', isEyeClosed);
    document.getElementById('eyeIcon').className = isEyeClosed ? 'bi bi-eye-slash' : 'bi bi-eye';
}

function handleLogout(customMsg = 'You have signed out of ApexBank.') {
    currentUser = null;
    beneficiariesList = [];
    latestTransactions = [];
    document.getElementById('userDashboard').style.display = 'none';
    document.getElementById('authSection').style.display = 'grid';
    document.getElementById('logoutBtn').style.display = 'none';
    document.getElementById('navAccNo').textContent = 'Guest session';
    document.getElementById('loginPin').value = '';
    setAuthTab('login');
    if (customMsg) showMsg(customMsg);
}

function fillSelfAcc() {
    if (currentUser) {
        document.getElementById('depTargetAcc').value = currentUser.accNo;
    }
}

async function refreshUserSession() {
    const fresh = await request('/api/login', { accNo: currentUser.accNo, pin: currentUser.pin });
    currentUser = fresh;
    currentUser.pin = currentUser.pin;
    updateUI();
    await fetchAnalytics();
}

async function handleDeposit(event) {
    event.preventDefault();
    const form = event.target;
    const targetAcc = document.getElementById('depTargetAcc').value.trim().toUpperCase();
    const amount = Number(document.getElementById('depAmt').value);

    try {
        const data = await request('/api/deposit', { targetAcc, amount, depositor: currentUser.name });
        if (targetAcc === currentUser.accNo) {
            await refreshUserSession();
        }
        showMsg(data.message || 'Deposit completed successfully.');
        form.reset();
    } catch (error) {
        showMsg(error.message, true);
    }
}

async function handleWithdraw(event) {
    event.preventDefault();
    const form = event.target;
    const amount = Number(document.getElementById('withAmt').value);
    const pin = document.getElementById('withPin').value;

    try {
        const data = await request('/api/withdraw', { accNo: currentUser.accNo, amount, pin });
        await refreshUserSession();
        showMsg(data.message || 'Withdrawal completed successfully.');
        form.reset();
    } catch (error) {
        showMsg(error.message, true);
    }
}

function handleTransfer(event) {
    event.preventDefault();
    const form = event.target;
    const to = document.getElementById('transToAcc').value.trim().toUpperCase();
    const amount = Number(document.getElementById('transAmt').value);
    const pin = document.getElementById('transPin').value;

    if (to === currentUser.accNo) {
        showMsg('You cannot transfer money to your own account.', true);
        return;
    }

    openConfirmModal(
        'Confirm money transfer',
        'Send ' + formatCurrency(amount) + ' from ' + currentUser.accNo + ' to account ' + to + '?',
        'Confirm transfer',
        false,
        async () => {
            try {
                const data = await request('/api/transfer', { from: currentUser.accNo, to, amount, pin });
                await refreshUserSession();
                showMsg(data.message || 'Transfer completed successfully.');
                form.reset();
            } catch (error) {
                showMsg(error.message, true);
            }
        }
    );
}

async function fetchPassbook() {
    try {
        const url = '/api/transactions?accNo=' + encodeURIComponent(currentUser.accNo) + '&pin=' + encodeURIComponent(currentUser.pin);
        const transactions = await request(url);
        latestTransactions = transactions.filter((t) => {
            return t.accNo && t.accNo.toUpperCase() === currentUser.accNo.toUpperCase();
        });
        renderPassbook();
    } catch (error) {
        showMsg(error.message, true);
    }
}

function renderPassbook() {
    const tbody = document.getElementById('passbookTbody');
    const query = document.getElementById('txnSearch').value.trim().toLowerCase();
    const typeFilter = document.getElementById('txnTypeFilter').value;
    const sortBy = document.getElementById('txnSort').value;

    let rows = latestTransactions.filter((t) => {
        const matchesType = typeFilter === 'ALL' || t.type === typeFilter;
        const matchesQuery = !query || String(t.id).includes(query) || (t.remark && t.remark.toLowerCase().includes(query));
        return matchesType && matchesQuery;
    });

    if (sortBy === 'newest') rows = rows.slice().reverse();
    else if (sortBy === 'amount_desc') rows = rows.slice().sort((a, b) => b.amount - a.amount);
    else if (sortBy === 'amount_asc') rows = rows.slice().sort((a, b) => a.amount - b.amount);

    if (rows.length === 0) {
        tbody.innerHTML = '<tr><td colspan="6" class="empty-cell">No matching transactions found.</td></tr>';
        return;
    }

    let html = '';
    rows.forEach((t) => {
        html += '<tr>'
            + '<td>#' + t.id + '</td>'
            + '<td><strong>' + escapeHtml(t.type) + '</strong></td>'
            + '<td>₹' + Number(t.amount).toFixed(2) + '</td>'
            + '<td>₹' + Number(t.balance).toFixed(2) + '</td>'
            + '<td>' + escapeHtml(t.remark) + '</td>'
            + '<td>' + escapeHtml(t.timestamp || '—') + '</td>'
            + '</tr>';
    });
    tbody.innerHTML = html;
}

async function fetchBeneficiaries() {
    if (!currentUser) return;
    try {
        const url = '/api/beneficiaries?accNo=' + encodeURIComponent(currentUser.accNo) + '&pin=' + encodeURIComponent(currentUser.pin);
        beneficiariesList = await request(url);
    } catch (e) {
        beneficiariesList = [];
    }
    renderBeneficiaries();
}

async function handleAddBeneficiary(event) {
    event.preventDefault();
    const form = event.target;
    const name = document.getElementById('benName').value.trim();
    const targetAcc = document.getElementById('benAcc').value.trim().toUpperCase();

    try {
        await request('/api/beneficiaries', {
            action: 'add',
            accNo: currentUser.accNo,
            pin: currentUser.pin,
            targetAcc,
            name
        });
        form.reset();
        showMsg('Beneficiary saved.');
        await fetchBeneficiaries();
    } catch (error) {
        showMsg(error.message, true);
    }
}

async function deleteBeneficiary(targetAcc) {
    try {
        await request('/api/beneficiaries', {
            action: 'remove',
            accNo: currentUser.accNo,
            pin: currentUser.pin,
            targetAcc
        });
        showMsg('Beneficiary removed.');
        await fetchBeneficiaries();
    } catch (error) {
        showMsg(error.message, true);
    }
}

function renderBeneficiaries() {
    const tbody = document.getElementById('benTbody');
    if (beneficiariesList.length === 0) {
        tbody.innerHTML = '<tr><td colspan="3" class="empty-cell">No saved beneficiaries yet.</td></tr>';
        return;
    }
    let html = '';
    beneficiariesList.forEach((item) => {
        html += '<tr>'
            + '<td>' + escapeHtml(item.name) + '</td>'
            + '<td>' + escapeHtml(item.accNo) + '</td>'
            + '<td>'
            + '<button class="button button-outline button-small" onclick="quickTransfer(\'' + escapeHtml(item.accNo) + '\')">Transfer</button> '
            + '<button class="button button-small" style="background:#fff0ef;color:#a33d3d" onclick="deleteBeneficiary(\'' + escapeHtml(item.accNo) + '\')">Remove</button>'
            + '</td>'
            + '</tr>';
    });
    tbody.innerHTML = html;
}

function quickTransfer(accNo) {
    showSection('transfer');
    document.getElementById('transToAcc').value = accNo;
}

async function handleUpdateProfile(event) {
    event.preventDefault();
    const name = document.getElementById('setProfileName').value.trim();
    const email = document.getElementById('setProfileEmail').value.trim();
    const pin = document.getElementById('setProfilePin').value;

    try {
        const updated = await request('/api/update-profile', {
            accNo: currentUser.accNo,
            pin,
            name,
            email
        });
        currentUser.name = updated.name;
        currentUser.email = updated.email;
        updateUI();
        document.getElementById('setProfilePin').value = '';
        showMsg('Profile updated successfully.');
    } catch (error) {
        showMsg(error.message, true);
    }
}

function handleCloseAccount(event) {
    event.preventDefault();
    const form = event.target;
    const pin = document.getElementById('closeAccPin').value;

    openConfirmModal(
        'Close your ApexBank account?',
        'This will permanently close ' + currentUser.accNo + '. Your balance must be ₹0.00.',
        'Close account',
        true,
        async () => {
            try {
                const res = await request('/api/close-account', { accNo: currentUser.accNo, pin });
                form.reset();
                handleLogout(res.message || 'Account closed successfully.');
            } catch (error) {
                showMsg(error.message, true);
            }
        }
    );
}

function downloadStatement() {
    if (latestTransactions.length === 0) {
        showMsg('There are no transactions to download yet.', true);
        return;
    }
    const rows = [['Reference', 'Type', 'Amount', 'Balance', 'Remark', 'Timestamp']];
    latestTransactions.forEach((t) => {
        rows.push([t.id, t.type, t.amount, t.balance, t.remark, t.timestamp || '']);
    });
    const csv = rows.map((row) => {
        return row.map((value) => '"' + String(value).replace(/"/g, '""') + '"').join(',');
    }).join('\n');
    const blob = new Blob([csv], { type: 'text/csv;charset=utf-8;' });
    const link = document.createElement('a');
    link.href = URL.createObjectURL(blob);
    link.download = 'ApexBank-' + currentUser.accNo + '-statement.csv';
    link.click();
    URL.revokeObjectURL(link.href);
}

function escapeHtml(value) {
    const str = value === null || value === undefined ? '' : String(value);
    return str.replace(/[&<>"']/g, (ch) => {
        const map = { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' };
        return map[ch];
    });
}
