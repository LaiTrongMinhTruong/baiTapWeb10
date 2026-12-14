document.addEventListener('DOMContentLoaded', () => {
  const loginForm = document.getElementById('login-form');
  if (loginForm) initLoginForm(loginForm);

  const registerForm = document.getElementById('register-form');
  if (registerForm) initRegisterForm(registerForm);

  const verifyForm = document.getElementById('verify-otp-form');
  if (verifyForm) initVerifyOtpForm(verifyForm);

  const forgotForm = document.getElementById('forgot-password-form');
  if (forgotForm) initForgotPasswordForm(forgotForm);

  const resetForm = document.getElementById('reset-password-form');
  if (resetForm) initResetPasswordForm(resetForm);
});

function initLoginForm(form) {
  Vaulta.redirectIfAuthenticated();

  form.addEventListener('submit', async (e) => {
    e.preventDefault();
    Vaulta.clearFormErrors(form);

    const email = form.email.value.trim();
    const password = form.password.value;
    const errors = {};
    if (!email) errors.email = 'Vui lòng nhập địa chỉ email.';
    if (!password) errors.password = 'Vui lòng nhập mật khẩu.';
    if (Object.keys(errors).length) {
      Vaulta.showFieldErrors(form, errors);
      return;
    }

    const submitBtn = form.querySelector('button[type="submit"]');
    Vaulta.setButtonLoading(submitBtn, true, 'Đang đăng nhập...');

    try {
      const data = await Vaulta.apiFetch('/auth/login', {
        method: 'POST',
        body: JSON.stringify({ email, password })
      });
      Vaulta.setSession(data.token, data.user);
      window.location.replace('/');
    } catch (err) {
      if (err.fieldErrors) {
        Vaulta.showFieldErrors(form, err.fieldErrors);
      }
      if (err.code === 'ACCOUNT_NOT_VERIFIED') {
        const alertEl = form.querySelector('[data-form-alert]');
        if (alertEl) {
          alertEl.innerHTML = `${Vaulta.escapeHtml(err.message)} <a href="/verify-otp?email=${encodeURIComponent(email)}" style="font-weight:600;text-decoration:underline;">Xác thực ngay</a>`;
          alertEl.className = 'form-alert alert-danger visible';
        }
      } else {
        Vaulta.showFormAlert(form, err.message, 'danger');
      }
    } finally {
      Vaulta.setButtonLoading(submitBtn, false);
    }
  });
}

function initRegisterForm(form) {
  Vaulta.redirectIfAuthenticated();

  form.addEventListener('submit', async (e) => {
    e.preventDefault();
    Vaulta.clearFormErrors(form);

    const fullName = form.fullName.value.trim();
    const email = form.email.value.trim();
    const password = form.password.value;
    const confirmPassword = form.confirmPassword.value;

    const errors = {};
    if (fullName.length < 2) errors.fullName = 'Họ và tên phải có ít nhất 2 ký tự.';
    if (!email || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) errors.email = 'Địa chỉ email không hợp lệ.';
    if (password.length < 8) errors.password = 'Mật khẩu phải có ít nhất 8 ký tự.';
    if (password !== confirmPassword) errors.confirmPassword = 'Mật khẩu xác nhận không khớp.';

    if (Object.keys(errors).length) {
      Vaulta.showFieldErrors(form, errors);
      return;
    }

    const submitBtn = form.querySelector('button[type="submit"]');
    Vaulta.setButtonLoading(submitBtn, true, 'Đang tạo tài khoản...');

    try {
      await Vaulta.apiFetch('/auth/signup', {
        method: 'POST',
        body: JSON.stringify({ fullName, email, password, confirmPassword })
      });
      window.location.href = `/verify-otp?email=${encodeURIComponent(email)}`;
    } catch (err) {
      if (err.fieldErrors) {
        Vaulta.showFieldErrors(form, err.fieldErrors);
      }
      Vaulta.showFormAlert(form, err.message, 'danger');
    } finally {
      Vaulta.setButtonLoading(submitBtn, false);
    }
  });
}

function initVerifyOtpForm(form) {
  const resendBtn = document.getElementById('resend-otp-btn');
  let cooldownTimer = null;

  function startCooldown(seconds) {
    if (!resendBtn) return;
    let remaining = seconds;
    resendBtn.disabled = true;
    resendBtn.textContent = `Gửi lại mã sau ${remaining}s`;
    if (cooldownTimer) clearInterval(cooldownTimer);
    cooldownTimer = setInterval(() => {
      remaining -= 1;
      if (remaining <= 0) {
        clearInterval(cooldownTimer);
        resendBtn.disabled = false;
        resendBtn.textContent = 'Gửi lại mã OTP';
      } else {
        resendBtn.textContent = `Gửi lại mã sau ${remaining}s`;
      }
    }, 1000);
  }

  if (resendBtn) {
    resendBtn.addEventListener('click', async () => {
      Vaulta.clearFormErrors(form);
      const email = form.email.value.trim();
      if (!email) {
        Vaulta.showFieldErrors(form, { email: 'Vui lòng nhập email đã đăng ký.' });
        return;
      }
      Vaulta.setButtonLoading(resendBtn, true, 'Đang gửi...');
      try {
        const res = await Vaulta.apiFetch('/auth/resend-otp', {
          method: 'POST',
          body: JSON.stringify({ email, purpose: 'VERIFY_EMAIL' })
        });
        Vaulta.showFormAlert(form, res.message, 'success');
        Vaulta.setButtonLoading(resendBtn, false);
        startCooldown(60);
      } catch (err) {
        Vaulta.setButtonLoading(resendBtn, false);
        Vaulta.showFormAlert(form, err.message, 'danger');
      }
    });
  }

  form.addEventListener('submit', async (e) => {
    e.preventDefault();
    Vaulta.clearFormErrors(form);

    const email = form.email.value.trim();
    const otp = form.otp.value.trim();
    const errors = {};
    if (!email) errors.email = 'Vui lòng nhập email.';
    if (!/^\d{6}$/.test(otp)) errors.otp = 'Mã OTP phải gồm đúng 6 chữ số.';
    if (Object.keys(errors).length) {
      Vaulta.showFieldErrors(form, errors);
      return;
    }

    const submitBtn = form.querySelector('button[type="submit"]');
    Vaulta.setButtonLoading(submitBtn, true, 'Đang xác thực...');

    try {
      const res = await Vaulta.apiFetch('/auth/verify-otp', {
        method: 'POST',
        body: JSON.stringify({ email, otp })
      });
      Vaulta.showFormAlert(form, res.message, 'success');
      setTimeout(() => {
        window.location.href = '/login';
      }, 1100);
    } catch (err) {
      if (err.fieldErrors) Vaulta.showFieldErrors(form, err.fieldErrors);
      Vaulta.showFormAlert(form, err.message, 'danger');
    } finally {
      Vaulta.setButtonLoading(submitBtn, false);
    }
  });
}

function initForgotPasswordForm(form) {
  form.addEventListener('submit', async (e) => {
    e.preventDefault();
    Vaulta.clearFormErrors(form);

    const email = form.email.value.trim();
    if (!email || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
      Vaulta.showFieldErrors(form, { email: 'Vui lòng nhập địa chỉ email hợp lệ.' });
      return;
    }

    const submitBtn = form.querySelector('button[type="submit"]');
    Vaulta.setButtonLoading(submitBtn, true, 'Đang gửi mã OTP...');

    try {
      const res = await Vaulta.apiFetch('/auth/forgot-password', {
        method: 'POST',
        body: JSON.stringify({ email })
      });
      Vaulta.showFormAlert(form, res.message, 'success');
      setTimeout(() => {
        window.location.href = `/reset-password?email=${encodeURIComponent(email)}`;
      }, 1000);
    } catch (err) {
      if (err.fieldErrors) Vaulta.showFieldErrors(form, err.fieldErrors);
      Vaulta.showFormAlert(form, err.message, 'danger');
    } finally {
      Vaulta.setButtonLoading(submitBtn, false);
    }
  });
}

function initResetPasswordForm(form) {
  form.addEventListener('submit', async (e) => {
    e.preventDefault();
    Vaulta.clearFormErrors(form);

    const email = form.email.value.trim();
    const otp = form.otp.value.trim();
    const newPassword = form.newPassword.value;
    const confirmPassword = form.confirmPassword.value;

    const errors = {};
    if (!email) errors.email = 'Vui lòng nhập email.';
    if (!/^\d{6}$/.test(otp)) errors.otp = 'Mã OTP phải gồm đúng 6 chữ số.';
    if (newPassword.length < 8) errors.newPassword = 'Mật khẩu mới phải có ít nhất 8 ký tự.';
    if (newPassword !== confirmPassword) errors.confirmPassword = 'Mật khẩu xác nhận không khớp.';
    if (Object.keys(errors).length) {
      Vaulta.showFieldErrors(form, errors);
      return;
    }

    const submitBtn = form.querySelector('button[type="submit"]');
    Vaulta.setButtonLoading(submitBtn, true, 'Đang đặt lại mật khẩu...');

    try {
      const res = await Vaulta.apiFetch('/auth/reset-password', {
        method: 'POST',
        body: JSON.stringify({ email, otp, newPassword, confirmPassword })
      });
      Vaulta.showFormAlert(form, res.message, 'success');
      setTimeout(() => {
        window.location.href = '/login';
      }, 1200);
    } catch (err) {
      if (err.fieldErrors) Vaulta.showFieldErrors(form, err.fieldErrors);
      Vaulta.showFormAlert(form, err.message, 'danger');
    } finally {
      Vaulta.setButtonLoading(submitBtn, false);
    }
  });
}
