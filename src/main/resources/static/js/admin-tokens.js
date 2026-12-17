let tokenPage = 0;
let tokenKeyword = '';
let tokenStatus = 'ALL';

const REASON_LABELS = {
  LOGOUT: 'Đăng xuất',
  LOGOUT_ALL: 'Đăng xuất tất cả',
  ROTATED: 'Đã xoay vòng',
  REUSE_DETECTED: 'Phát hiện tái sử dụng',
  ADMIN: 'Quản trị thu hồi',
  PASSWORD_CHANGED: 'Đổi mật khẩu',
  ACCOUNT_LOCKED: 'Khóa tài khoản',
  USER_SESSION_REVOKED: 'Đóng thiết bị'
};

document.addEventListener('DOMContentLoaded', async () => {
  const user = await Vaulta.requireAuth({ adminOnly: true });
  if (!user) return;

  await loadTokens(0);
  document.getElementById('tokens-loader').classList.add('hidden');
  document.getElementById('tokens-content').classList.remove('hidden');

  document.getElementById('token-filter-form').addEventListener('submit', (e) => {
    e.preventDefault();
    tokenKeyword = document.getElementById('token-search-input').value.trim();
    tokenStatus = document.getElementById('token-status-select').value;
    loadTokens(0);
  });

  document.getElementById('token-status-select').addEventListener('change', () => {
    tokenStatus = document.getElementById('token-status-select').value;
    loadTokens(0);
  });

  document.getElementById('refresh-tokens-btn').addEventListener('click', () => loadTokens(tokenPage));
  document.getElementById('tokens-prev-btn').addEventListener('click', () => {
    if (tokenPage > 0) loadTokens(tokenPage - 1);
  });
  document.getElementById('tokens-next-btn').addEventListener('click', () => loadTokens(tokenPage + 1));
});

async function loadTokens(page) {
  try {
    const params = new URLSearchParams({
      page: String(page),
      size: '15',
      status: tokenStatus
    });
    if (tokenKeyword) params.set('keyword', tokenKeyword);

    const data = await Vaulta.apiFetch(`/api/admin/tokens?${params.toString()}`);
    tokenPage = data.page;

    const tbody = document.getElementById('tokens-table-body');
    if (!data.content.length) {
      tbody.innerHTML = `
        <tr>
          <td colspan="6">
            <div class="empty-state">
              <p class="empty-state-title">Chưa có bản ghi token nào</p>
              <p>Không tìm thấy refresh token phù hợp với bộ lọc hiện tại.</p>
            </div>
          </td>
        </tr>`;
    } else {
      tbody.innerHTML = data.content.map(t => {
        let statusBadge = '<span class="badge badge-neutral">Hết hạn</span>';
        if (t.status === 'ACTIVE') {
          statusBadge = '<span class="badge badge-success">Đang hoạt động</span>';
        } else if (t.status === 'REVOKED') {
          const reasonText = REASON_LABELS[t.revokedReason] || t.revokedReason || 'Đã thu hồi';
          const badgeClass = t.revokedReason === 'REUSE_DETECTED' ? 'badge-danger' : 'badge-warning';
          statusBadge = `<span class="badge ${badgeClass}">${Vaulta.escapeHtml(reasonText)}</span>`;
        }

        return `
          <tr>
            <td>#${t.id}</td>
            <td>
              <div style="font-weight:600;">${Vaulta.escapeHtml(t.userFullName)}</div>
              <div style="font-size:12.5px;color:var(--text-muted);">${Vaulta.escapeHtml(t.userEmail)}</div>
            </td>
            <td>
              <div style="font-weight:500;">${Vaulta.escapeHtml(t.deviceLabel || 'Không rõ')}</div>
              <div style="font-size:12.5px;color:var(--text-muted);">IP: ${Vaulta.escapeHtml(t.ipAddress || '—')}</div>
            </td>
            <td style="font-size:12.5px;color:var(--text-secondary);">
              <div>Cấp: ${Vaulta.formatDateTime(t.issuedAt)}</div>
              <div>Hạn: ${Vaulta.formatDateTime(t.expiresAt)}</div>
            </td>
            <td>${statusBadge}</td>
            <td style="text-align:right;">
              ${t.status === 'ACTIVE' ? `
                <button type="button" class="btn btn-danger-outline btn-sm"
                        data-revoke-token="${t.id}" data-token-email="${Vaulta.escapeHtml(t.userEmail)}">
                  Thu hồi
                </button>` : '<span style="color:var(--text-muted);font-size:12.5px;">—</span>'}
            </td>
          </tr>
        `;
      }).join('');

      tbody.querySelectorAll('[data-revoke-token]').forEach(btn => {
        btn.addEventListener('click', () => handleRevokeToken(btn));
      });
    }

    const totalPages = Math.max(data.totalPages, 1);
    document.getElementById('tokens-pagination-info').textContent =
      `Trang ${data.page + 1} / ${totalPages} · Tổng ${data.totalElements} token`;
    document.getElementById('tokens-prev-btn').disabled = data.first;
    document.getElementById('tokens-next-btn').disabled = data.last;
  } catch (err) {
    if (err.status === 401) {
      Vaulta.clearSession();
      window.location.replace('/login');
      return;
    }
    Vaulta.showToast(err.message, 'danger');
  }
}

async function handleRevokeToken(btn) {
  const tokenId = btn.dataset.revokeToken;
  const email = btn.dataset.tokenEmail;

  const confirmed = await Vaulta.confirmAction({
    title: `Thu hồi token #${tokenId}?`,
    message: `Phiên đăng nhập tương ứng của ${email} sẽ bị ngắt ngay lập tức.`,
    confirmText: 'Thu hồi token',
    danger: true
  });
  if (!confirmed) return;

  Vaulta.setButtonLoading(btn, true, 'Đang thu hồi...');
  try {
    await Vaulta.apiFetch(`/api/admin/tokens/${tokenId}`, { method: 'DELETE' });
    Vaulta.showToast(`Đã thu hồi token #${tokenId}.`, 'success');
    await loadTokens(tokenPage);
  } catch (err) {
    if (err.status === 401) {
      Vaulta.clearSession();
      window.location.replace('/login');
      return;
    }
    Vaulta.showToast(err.message, 'danger');
    Vaulta.setButtonLoading(btn, false);
  }
}
