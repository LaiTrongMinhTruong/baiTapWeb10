document.addEventListener('DOMContentLoaded', async () => {
  const user = await Vaulta.requireAuth();
  if (!user) return;

  try {
    const profile = await Vaulta.apiFetch('/users/me');
    populateProfile(profile);
    document.getElementById('profile-loader').classList.add('hidden');
    document.getElementById('profile-content').classList.remove('hidden');
  } catch (err) {
    Vaulta.showToast(err.message, 'danger');
  }

  initAvatarUpload();
  initProfileForm();
  initChangePasswordForm();
});

function populateProfile(profile) {
  Vaulta.hydrateNavbar(profile);
  document.getElementById('prof-email').value = profile.email || '';
  document.getElementById('prof-fullname').value = profile.fullName || '';
  document.getElementById('prof-phone').value = profile.phone || '';
  Vaulta.renderAvatar(document.getElementById('profile-avatar-preview'), profile);
}

function initAvatarUpload() {
  const fileInput = document.getElementById('avatar-file-input');
  const chooseBtn = document.getElementById('choose-avatar-btn');
  const uploadBtn = document.getElementById('upload-avatar-btn');
  const fileNameEl = document.getElementById('avatar-file-name');
  const errorEl = document.getElementById('avatar-error');
  const previewEl = document.getElementById('profile-avatar-preview');

  const ALLOWED_TYPES = ['image/jpeg', 'image/png', 'image/webp', 'image/gif'];
  const MAX_BYTES = 5 * 1024 * 1024;
  let selectedFile = null;

  chooseBtn.addEventListener('click', () => fileInput.click());

  fileInput.addEventListener('change', () => {
    errorEl.textContent = '';
    errorEl.classList.remove('visible');
    const file = fileInput.files?.[0];
    if (!file) {
      selectedFile = null;
      uploadBtn.classList.add('hidden');
      fileNameEl.textContent = 'Chưa chọn tệp nào.';
      return;
    }

    if (!ALLOWED_TYPES.includes(file.type)) {
      selectedFile = null;
      uploadBtn.classList.add('hidden');
      errorEl.textContent = 'Định dạng ảnh không hợp lệ. Chỉ hỗ trợ JPG, PNG, WEBP hoặc GIF.';
      errorEl.classList.add('visible');
      fileInput.value = '';
      return;
    }

    if (file.size > MAX_BYTES) {
      selectedFile = null;
      uploadBtn.classList.add('hidden');
      errorEl.textContent = 'Kích thước ảnh vượt quá giới hạn 5MB.';
      errorEl.classList.add('visible');
      fileInput.value = '';
      return;
    }

    selectedFile = file;
    fileNameEl.textContent = `Đã chọn: ${file.name} (${(file.size / 1024).toFixed(0)} KB)`;
    uploadBtn.classList.remove('hidden');

    const reader = new FileReader();
    reader.onload = (e) => {
      previewEl.innerHTML = `<img src="${e.target.result}" alt="Xem trước ảnh đại diện">`;
    };
    reader.readAsDataURL(file);
  });

  uploadBtn.addEventListener('click', async () => {
    if (!selectedFile) return;
    errorEl.textContent = '';
    errorEl.classList.remove('visible');

    const formData = new FormData();
    formData.append('file', selectedFile);

    Vaulta.setButtonLoading(uploadBtn, true, 'Đang tải lên...');
    chooseBtn.disabled = true;

    try {
      const updated = await Vaulta.apiFetch('/users/me/avatar', {
        method: 'POST',
        body: formData
      });
      populateProfile(updated);
      selectedFile = null;
      fileInput.value = '';
      fileNameEl.textContent = 'Ảnh đại diện đã được cập nhật.';
      uploadBtn.classList.add('hidden');
      Vaulta.showToast('Cập nhật ảnh đại diện thành công.', 'success');
    } catch (err) {
      errorEl.textContent = err.message;
      errorEl.classList.add('visible');
      Vaulta.showToast(err.message, 'danger');
    } finally {
      Vaulta.setButtonLoading(uploadBtn, false);
      chooseBtn.disabled = false;
    }
  });
}

function initProfileForm() {
  const form = document.getElementById('profile-form');
  form.addEventListener('submit', async (e) => {
    e.preventDefault();
    Vaulta.clearFormErrors(form);

    const fullName = form.fullName.value.trim();
    const phone = form.phone.value.trim();

    if (fullName.length < 2) {
      Vaulta.showFieldErrors(form, { fullName: 'Họ và tên phải có ít nhất 2 ký tự.' });
      return;
    }

    const submitBtn = form.querySelector('button[type="submit"]');
    Vaulta.setButtonLoading(submitBtn, true, 'Đang lưu...');

    try {
      const updated = await Vaulta.apiFetch('/users/me', {
        method: 'PUT',
        body: JSON.stringify({ fullName, phone: phone || null })
      });
      populateProfile(updated);
      Vaulta.showFormAlert(form, 'Đã lưu thông tin hồ sơ cá nhân.', 'success');
      Vaulta.showToast('Cập nhật hồ sơ thành công.', 'success');
    } catch (err) {
      if (err.fieldErrors) Vaulta.showFieldErrors(form, err.fieldErrors);
      Vaulta.showFormAlert(form, err.message, 'danger');
    } finally {
      Vaulta.setButtonLoading(submitBtn, false);
    }
  });
}

function initChangePasswordForm() {
  const form = document.getElementById('change-password-form');
  form.addEventListener('submit', async (e) => {
    e.preventDefault();
    Vaulta.clearFormErrors(form);

    const currentPassword = form.currentPassword.value;
    const newPassword = form.newPassword.value;
    const confirmPassword = form.confirmPassword.value;

    const errors = {};
    if (!currentPassword) errors.currentPassword = 'Vui lòng nhập mật khẩu hiện tại.';
    if (newPassword.length < 8) errors.newPassword = 'Mật khẩu mới phải có ít nhất 8 ký tự.';
    if (newPassword !== confirmPassword) errors.confirmPassword = 'Mật khẩu xác nhận không khớp.';
    if (Object.keys(errors).length) {
      Vaulta.showFieldErrors(form, errors);
      return;
    }

    const submitBtn = form.querySelector('button[type="submit"]');
    Vaulta.setButtonLoading(submitBtn, true, 'Đang cập nhật...');

    try {
      const res = await Vaulta.apiFetch('/users/me/change-password', {
        method: 'POST',
        body: JSON.stringify({ currentPassword, newPassword, confirmPassword })
      });
      Vaulta.showFormAlert(form, res.message, 'success');
      Vaulta.clearSession();
      setTimeout(() => {
        window.location.replace('/login');
      }, 1400);
    } catch (err) {
      if (err.fieldErrors) Vaulta.showFieldErrors(form, err.fieldErrors);
      Vaulta.showFormAlert(form, err.message, 'danger');
    } finally {
      Vaulta.setButtonLoading(submitBtn, false);
    }
  });
}
