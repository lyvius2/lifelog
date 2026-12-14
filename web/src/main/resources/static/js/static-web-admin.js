/*
  정적 웹페이지 관리 화면(/content/static-web)의 동작입니다.

  신규 등록은 이 파일에 없습니다 — fragments/modals.html 의 등록 모달과
  /js/static-web.js 를 그대로 씁니다. 등록이 끝나면 static-web.js 가
  onStaticWebRegistered 를 불러주므로 여기서 목록만 다시 읽습니다.

  행의 버튼은 onclick 대신 tbody 한 곳에서 위임으로 받습니다. 경로를 마크업에
  문자열로 박아 넣지 않아도 되고, 목록을 다시 그려도 핸들러가 살아 있습니다.
*/

var swaEditing = null;
var swaDeleting = null;

/* 이보다 크면 편집이 눈에 띄게 느려집니다. 막지는 않고 알려만 줍니다. */
var SWA_LARGE_BYTES = 2 * 1024 * 1024;

document.addEventListener('DOMContentLoaded', function() {
    document.getElementById('swa-rows').addEventListener('click', onStaticWebRowClick);
    loadStaticWebPages();
});

/* ═══ 목록 ═══ */
function loadStaticWebPages() {
    setStaticWebRowsState('불러오는 중…');
    fetch('/api/static-page')
        .then(function(res) { return res.json(); })
        .then(function(result) {
            if (result.success && result.data) {
                renderStaticWebPages(result.data);
            } else {
                setStaticWebRowsState(result.message || '목록을 불러오지 못했습니다.', true);
            }
        })
        .catch(function() { setStaticWebRowsState('서버와 통신할 수 없습니다.', true); });
}

function renderStaticWebPages(pages) {
    var tbody = document.getElementById('swa-rows');
    if (!pages.length) {
        setStaticWebRowsState('등록된 정적 웹페이지가 없습니다.');
        return;
    }
    tbody.innerHTML = pages.map(staticWebRowHtml).join('');
}

function staticWebRowHtml(page) {
    var path = escapeStaticWebHtml(page.path);
    return '<tr>'
        + '<td>'
        + '<a class="swa-path" href="' + escapeStaticWebHtml(page.url) + '" target="_blank" rel="noopener">/static/' + path + '</a>'
        + (page.title ? '<span class="swa-page-title">' + escapeStaticWebHtml(page.title) + '</span>' : '')
        + '</td>'
        + '<td>' + escapeStaticWebHtml(describeStaticWebSource(page)) + '</td>'
        + '<td>' + staticWebBadge(page.isPublic) + '</td>'
        + '<td class="swa-col-opt swa-num">' + formatStaticWebBytes(page.byteSize) + '</td>'
        + '<td class="swa-col-opt swa-num">' + formatStaticWebDate(page.createdAt) + '</td>'
        + '<td class="swa-col-opt swa-num">' + formatStaticWebDate(page.updatedAt) + '</td>'
        + '<td><div class="swa-row-actions">'
        + '<button class="swa-btn swa-btn-sm" data-action="edit" data-path="' + path + '">수정</button>'
        + '<button class="swa-btn swa-btn-sm swa-btn-danger" data-action="delete" data-path="' + path + '">삭제</button>'
        + '</div></td>'
        + '</tr>';
}

function staticWebBadge(isPublic) {
    return isPublic
        ? '<span class="swa-badge">전체 공개</span>'
        : '<span class="swa-badge swa-badge-private">관리자 전용</span>';
}

function onStaticWebRowClick(e) {
    var button = e.target.closest('button[data-action]');
    if (!button) return;
    var path = button.getAttribute('data-path');
    if (button.getAttribute('data-action') === 'edit') openStaticWebEdit(path);
    else openStaticWebDelete(path);
}

function setStaticWebRowsState(message, isError) {
    document.getElementById('swa-rows').innerHTML =
        '<tr><td colspan="7"><div class="swa-state' + (isError ? ' swa-state-error' : '') + '">'
        + escapeStaticWebHtml(message) + '</div></td></tr>';
}

/* 등록 모달이 등록을 마치면 static-web.js 가 불러줍니다. */
function onStaticWebRegistered() {
    loadStaticWebPages();
}

/* ═══ 수정 ═══ */
function openStaticWebEdit(path) {
    swaEditing = path;
    showStaticWebNotice('');
    document.getElementById('swa-edit-error').textContent = '';
    document.getElementById('swa-edit-meta').textContent = '불러오는 중…';
    document.getElementById('swa-edit-markup').value = '';
    document.getElementById('swa-edit-save').disabled = true;
    document.getElementById('swa-edit-modal').classList.add('open');

    fetch('/api/static-page/' + encodeURIComponent(path))
        .then(function(res) { return res.json(); })
        .then(function(result) {
            if (result.success && result.data) {
                fillStaticWebEdit(result.data);
            } else {
                document.getElementById('swa-edit-error').textContent =
                    result.message || '불러오지 못했습니다.';
                document.getElementById('swa-edit-meta').textContent = '';
            }
        })
        .catch(function() {
            document.getElementById('swa-edit-error').textContent = '서버와 통신할 수 없습니다.';
            document.getElementById('swa-edit-meta').textContent = '';
        });
}

function fillStaticWebEdit(page) {
    document.getElementById('swa-edit-meta').innerHTML =
        '<strong>/static/' + escapeStaticWebHtml(page.path) + '</strong><br />'
        + escapeStaticWebHtml(describeStaticWebSource(page))
        + ' · ' + formatStaticWebBytes(page.byteSize)
        + ' · ' + formatStaticWebDate(page.createdAt) + ' 등록'
        + (page.updatedAt ? ' · ' + formatStaticWebDate(page.updatedAt) + ' 수정' : '');
    document.getElementById('swa-edit-markup').value = page.markup || '';
    document.getElementById('swa-edit-public').checked = !!page.isPublic;
    document.getElementById('swa-edit-save').disabled = false;
    if (page.byteSize > SWA_LARGE_BYTES) {
        document.getElementById('swa-edit-error').textContent =
            '마크업이 커서 편집이 느릴 수 있습니다.';
    }
}

function closeStaticWebEdit() {
    document.getElementById('swa-edit-modal').classList.remove('open');
    document.getElementById('swa-edit-markup').value = '';
    swaEditing = null;
}

function saveStaticWebEdit() {
    if (!swaEditing) return;
    var markup = document.getElementById('swa-edit-markup').value;
    var errorEl = document.getElementById('swa-edit-error');
    var saveEl = document.getElementById('swa-edit-save');

    var validationMessage = validateStaticWebEditMarkup(markup);
    if (validationMessage) {
        errorEl.textContent = validationMessage;
        return;
    }

    errorEl.textContent = '';
    saveEl.disabled = true;
    fetch('/api/static-page/' + encodeURIComponent(swaEditing), {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
            markup: markup.trim() ? markup : null,
            isPublic: document.getElementById('swa-edit-public').checked
        })
    })
        .then(function(res) { return res.json(); })
        .then(function(result) {
            if (result.success) {
                closeStaticWebEdit();
                showStaticWebNotice('저장했습니다.');
                loadStaticWebPages();
            } else {
                errorEl.textContent = result.message || '저장할 수 없습니다.';
                saveEl.disabled = false;
            }
        })
        .catch(function() {
            errorEl.textContent = '서버와 통신할 수 없습니다.';
            saveEl.disabled = false;
        });
}

/* 비워 두면 마크업은 건드리지 않습니다. 넣었으면 등록과 같은 규칙을 먼저 봅니다. */
function validateStaticWebEditMarkup(markup) {
    if (!markup.trim()) return null;
    if (!/<html|<body|<!doctype html/i.test(markup)) {
        return 'HTML 문서로 보이지 않습니다. <html> 또는 <body> 가 있어야 합니다.';
    }
    if (new Blob([markup]).size > STATIC_WEB_MAX_BYTES) {
        return '마크업이 너무 큽니다. 최대 5MB 까지 등록할 수 있습니다.';
    }
    return null;
}

/* ═══ 삭제 ═══ */
function openStaticWebDelete(path) {
    swaDeleting = path;
    showStaticWebNotice('');
    document.getElementById('swa-delete-path').textContent = '/static/' + path;
    document.getElementById('swa-delete-info').textContent = '';
    document.getElementById('swa-delete-error').textContent = '';
    document.getElementById('swa-delete-confirm').disabled = false;
    document.getElementById('swa-delete-modal').classList.add('open');
}

function closeStaticWebDelete() {
    document.getElementById('swa-delete-modal').classList.remove('open');
    swaDeleting = null;
}

function confirmStaticWebDelete() {
    if (!swaDeleting) return;
    var errorEl = document.getElementById('swa-delete-error');
    var confirmEl = document.getElementById('swa-delete-confirm');
    var path = swaDeleting;

    confirmEl.disabled = true;
    fetch('/api/static-page/delete?path=' + encodeURIComponent(path), { method: 'DELETE' })
        .then(function(res) { return res.json(); })
        .then(function(result) {
            if (result.success) {
                closeStaticWebDelete();
                showStaticWebNotice('/static/' + path + ' 를 삭제했습니다.');
                loadStaticWebPages();
            } else {
                errorEl.textContent = result.message || '삭제할 수 없습니다.';
                confirmEl.disabled = false;
            }
        })
        .catch(function() {
            errorEl.textContent = '서버와 통신할 수 없습니다.';
            confirmEl.disabled = false;
        });
}

/* ═══ 유틸 ═══ */
function showStaticWebNotice(message) {
    document.getElementById('swa-notice').textContent = message;
}

function formatStaticWebBytes(bytes) {
    if (typeof bytes !== 'number') return '—';
    if (bytes < 1024) return bytes + ' B';
    if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(1) + ' KB';
    return (bytes / 1024 / 1024).toFixed(1) + ' MB';
}

function formatStaticWebDate(value) {
    if (!value) return '—';
    return value.replace('T', ' ').slice(0, 16);
}

function escapeStaticWebHtml(text) {
    var div = document.createElement('div');
    div.textContent = text == null ? '' : text;
    return div.innerHTML;
}

document.addEventListener('keydown', function(e) {
    if (e.key !== 'Escape') return;
    if (document.getElementById('swa-edit-modal').classList.contains('open')) closeStaticWebEdit();
    else if (document.getElementById('swa-delete-modal').classList.contains('open')) closeStaticWebDelete();
});
