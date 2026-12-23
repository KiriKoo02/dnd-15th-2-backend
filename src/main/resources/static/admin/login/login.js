(function () {
	'use strict';

	var ENDPOINTS = {
		csrf: '/admin/csrf',
		login: '/admin/login',
		otp: '/admin/otp',
		password: '/admin/password',
		logout: '/admin/logout'
	};

	var STATES = {
		ANONYMOUS: 'anonymous',
		OTP_PENDING: 'otp-pending',
		PASSWORD_CHANGE_REQUIRED: 'password-change-required',
		PASSWORD_CHANGE_VOLUNTARY: 'password-change-voluntary',
		AUTHENTICATED: 'authenticated'
	};

	var ERROR_MESSAGES = {
		'CMN-VAL-001': '입력값을 다시 확인해 주세요.',
		'AUT-VAL-001': '아이디와 비밀번호를 올바르게 입력해 주세요.',
		'AUT-VAL-002': '아이디와 비밀번호를 올바르게 입력해 주세요.',
		'AUT-VAL-005': '새 비밀번호가 작성 규칙에 맞지 않습니다. 영문 대·소문자, 숫자, 특수문자 중 2종류 이상 10자 이상 또는 3종류 이상 8자 이상(최대 72자, ASCII 문자, 아이디와 다른 값)으로 입력해 주세요.',
		'AUT-APP-001': '아이디 또는 비밀번호가 올바르지 않습니다. 다시 확인해 주세요.',
		'AUT-APP-002': '연속으로 5회 실패해 계정이 15분간 잠겼습니다. 잠시 후 다시 시도해 주세요.',
		'AUT-APP-003': '사용할 수 없는 계정입니다. 관리자에게 문의해 주세요.',
		'AUT-APP-007': '짧은 시간에 로그인 시도가 너무 많습니다. 잠시 후 다시 시도해 주세요.',
		'AUT-APP-008': '비밀번호를 변경해야 서비스를 이용할 수 있습니다. 새 비밀번호를 설정해 주세요.',
		'AUT-APP-009': '현재 비밀번호가 올바르지 않습니다. 다시 확인해 주세요.',
		'AUT-APP-010': '현재 비밀번호와 다른 새 비밀번호를 입력해 주세요.',
		'AUT-APP-011': '인증 코드가 올바르지 않습니다. 인증 앱의 6자리 숫자를 확인해 다시 입력해 주세요. (이미 사용한 코드는 다시 사용할 수 없으며, 5회 연속 실패 시 15분간 잠깁니다.)',
		'AUT-APP-012': '2차 인증(OTP)을 먼저 완료해 주세요.',
		'AUT-APP-013': '2차 인증(OTP)이 등록되지 않은 계정입니다. 관리자에게 OTP 등록을 요청해 주세요.',
		'CMN-VAL-003': '세션이 만료되었습니다. 다시 로그인해 주세요.',
		'CMN-DOM-001': '보안 토큰이 만료되었거나 요청을 처리할 수 없습니다. 다시 시도해 주세요.',
		'CMN-INFRA-001': '일시적인 오류가 발생했습니다. 잠시 후 다시 시도해 주세요.'
	};

	/* 메모리에만 보관하는 CSRF 토큰과 현재 화면 상태 */
	var csrfState = {
		headerName: null,
		token: null
	};
	var currentState = STATES.ANONYMOUS;
	var busy = false;

	var el = {
		statusBanner: document.getElementById('status-banner'),
		errorBanner: document.getElementById('error-banner'),
		csrfRetryRow: document.getElementById('csrf-retry-row'),
		csrfRetryButton: document.getElementById('csrf-retry-button'),
		stepLogin: document.getElementById('step-indicator-login'),
		stepOtp: document.getElementById('step-indicator-otp'),
		stepPassword: document.getElementById('step-indicator-password'),
		viewLogin: document.getElementById('view-login'),
		viewOtp: document.getElementById('view-otp'),
		viewPassword: document.getElementById('view-password'),
		viewDone: document.getElementById('view-done'),
		loginForm: document.getElementById('login-form'),
		loginId: document.getElementById('login-id'),
		loginPassword: document.getElementById('login-password'),
		loginSubmit: document.getElementById('login-submit'),
		otpForm: document.getElementById('otp-form'),
		otpCode: document.getElementById('otp-code'),
		otpSubmit: document.getElementById('otp-submit'),
		otpLogout: document.getElementById('otp-logout'),
		passwordForm: document.getElementById('password-form'),
		passwordStageBadge: document.getElementById('password-stage-badge'),
		passwordRequiredDesc: document.getElementById('password-required-desc'),
		passwordVoluntaryDesc: document.getElementById('password-voluntary-desc'),
		currentPassword: document.getElementById('current-password'),
		newPassword: document.getElementById('new-password'),
		confirmPassword: document.getElementById('confirm-password'),
		checkAscii: document.getElementById('check-ascii'),
		checkComplexity: document.getElementById('check-complexity'),
		checkMatch: document.getElementById('check-match'),
		passwordSubmit: document.getElementById('password-submit'),
		passwordCancel: document.getElementById('password-cancel'),
		passwordLogout: document.getElementById('password-logout'),
		openPasswordChange: document.getElementById('open-password-change'),
		doneLogout: document.getElementById('done-logout')
	};

	function resolveInitialState(raw) {
		if (raw === STATES.OTP_PENDING) {
			return STATES.OTP_PENDING;
		}
		if (raw === STATES.PASSWORD_CHANGE_REQUIRED) {
			return STATES.PASSWORD_CHANGE_REQUIRED;
		}
		if (raw === STATES.AUTHENTICATED) {
			return STATES.AUTHENTICATED;
		}
		return STATES.ANONYMOUS;
	}

	function clearMessages() {
		el.errorBanner.textContent = '';
		el.errorBanner.hidden = true;
		el.statusBanner.textContent = '';
		el.statusBanner.hidden = true;
		el.statusBanner.classList.remove('banner-success');
		el.statusBanner.classList.add('banner-info');
		el.csrfRetryRow.hidden = true;
	}

	function showError(message, showCsrfRetry) {
		el.statusBanner.textContent = '';
		el.statusBanner.hidden = true;
		el.errorBanner.textContent = message;
		el.errorBanner.hidden = false;
		el.csrfRetryRow.hidden = !showCsrfRetry;
	}

	function showStatus(message, isSuccess) {
		el.errorBanner.textContent = '';
		el.errorBanner.hidden = true;
		el.csrfRetryRow.hidden = true;
		el.statusBanner.textContent = message;
		el.statusBanner.classList.toggle('banner-success', Boolean(isSuccess));
		el.statusBanner.classList.toggle('banner-info', !isSuccess);
		el.statusBanner.hidden = false;
	}

	function clearSensitiveInputs() {
		el.loginPassword.value = '';
		el.otpCode.value = '';
		el.currentPassword.value = '';
		el.newPassword.value = '';
		el.confirmPassword.value = '';
		updatePasswordChecklist();
	}

	function setBusy(nextBusy) {
		busy = nextBusy;
		var buttons = [
			el.loginSubmit,
			el.otpSubmit,
			el.otpLogout,
			el.passwordSubmit,
			el.passwordCancel,
			el.passwordLogout,
			el.openPasswordChange,
			el.doneLogout,
			el.csrfRetryButton
		];
		for (var i = 0; i < buttons.length; i += 1) {
			if (buttons[i]) {
				buttons[i].disabled = nextBusy;
			}
		}
	}

	function updateStepper(state) {
		var items = [el.stepLogin, el.stepOtp, el.stepPassword];
		for (var i = 0; i < items.length; i += 1) {
			items[i].classList.remove('is-active', 'is-complete');
		}
		if (state === STATES.ANONYMOUS) {
			el.stepLogin.classList.add('is-active');
			return;
		}
		if (state === STATES.OTP_PENDING) {
			el.stepLogin.classList.add('is-complete');
			el.stepOtp.classList.add('is-active');
			return;
		}
		if (state === STATES.PASSWORD_CHANGE_REQUIRED || state === STATES.PASSWORD_CHANGE_VOLUNTARY) {
			el.stepLogin.classList.add('is-complete');
			el.stepOtp.classList.add('is-complete');
			el.stepPassword.classList.add('is-active');
			return;
		}
		el.stepLogin.classList.add('is-complete');
		el.stepOtp.classList.add('is-complete');
		el.stepPassword.classList.add('is-complete');
	}

	function setState(nextState, focusTarget) {
		currentState = nextState;
		el.viewLogin.hidden = nextState !== STATES.ANONYMOUS;
		el.viewOtp.hidden = nextState !== STATES.OTP_PENDING;
		el.viewPassword.hidden =
			nextState !== STATES.PASSWORD_CHANGE_REQUIRED && nextState !== STATES.PASSWORD_CHANGE_VOLUNTARY;
		el.viewDone.hidden = nextState !== STATES.AUTHENTICATED;

		var isForcedPassword = nextState === STATES.PASSWORD_CHANGE_REQUIRED;
		el.passwordStageBadge.textContent = isForcedPassword ? '비밀번호 변경 필요' : '자발적 비밀번호 변경';
		el.passwordStageBadge.classList.toggle('stage-badge-warn', isForcedPassword);
		el.passwordRequiredDesc.hidden = !isForcedPassword;
		el.passwordVoluntaryDesc.hidden = isForcedPassword;
		el.passwordCancel.hidden = isForcedPassword;

		updateStepper(nextState);
		updatePasswordChecklist();

		if (focusTarget) {
			focusTarget.focus();
		}
	}

	function isPrintableAscii(value) {
		for (var i = 0; i < value.length; i += 1) {
			var code = value.charCodeAt(i);
			if (code < 32 || code > 126) {
				return false;
			}
		}
		return true;
	}

	function countCharacterTypes(value) {
		var upper = false;
		var lower = false;
		var digit = false;
		var special = false;
		for (var i = 0; i < value.length; i += 1) {
			var ch = value.charCodeAt(i);
			if (ch >= 65 && ch <= 90) {
				upper = true;
			} else if (ch >= 97 && ch <= 122) {
				lower = true;
			} else if (ch >= 48 && ch <= 57) {
				digit = true;
			} else {
				special = true;
			}
		}
		return (upper ? 1 : 0) + (lower ? 1 : 0) + (digit ? 1 : 0) + (special ? 1 : 0);
	}

	function updatePasswordChecklist() {
		var value = el.newPassword.value;
		var confirm = el.confirmPassword.value;
		var asciiOk = value.length > 0 && value.length <= 72 && isPrintableAscii(value);
		var types = asciiOk ? countCharacterTypes(value) : 0;
		var complexityOk = (types >= 3 && value.length >= 8) || (types >= 2 && value.length >= 10);
		var matchOk = value.length > 0 && value === confirm;

		el.checkAscii.classList.toggle('is-met', asciiOk);
		el.checkComplexity.classList.toggle('is-met', complexityOk);
		el.checkMatch.classList.toggle('is-met', matchOk);
	}

	function parseJsonSafely(response) {
		return response.text().then(function (text) {
			if (!text) {
				return null;
			}
			try {
				return JSON.parse(text);
			} catch (ignored) {
				return null;
			}
		});
	}

	function fetchCsrfToken() {
		return fetch(ENDPOINTS.csrf, {
			method: 'GET',
			credentials: 'same-origin',
			headers: {
				Accept: 'application/json'
			}
		})
			.then(function (response) {
				return parseJsonSafely(response).then(function (body) {
					if (!response.ok || !body || !body.data || !body.data.headerName || !body.data.token) {
						csrfState.headerName = null;
						csrfState.token = null;
						return false;
					}
					csrfState.headerName = String(body.data.headerName);
					csrfState.token = String(body.data.token);
					return true;
				});
			})
			.catch(function () {
				csrfState.headerName = null;
				csrfState.token = null;
				return false;
			});
	}

	function postJson(url, payload) {
		var ensureToken = csrfState.headerName && csrfState.token
			? Promise.resolve(true)
			: fetchCsrfToken();

		return ensureToken.then(function (ready) {
			if (!ready) {
				return {
					ok: false,
					status: 0,
					csrfUnavailable: true,
					body: null
				};
			}
			var headers = {
				Accept: 'application/json'
			};
			headers[csrfState.headerName] = csrfState.token;

			var options = {
				method: 'POST',
				credentials: 'same-origin',
				headers: headers
			};
			if (payload !== undefined) {
				headers['Content-Type'] = 'application/json';
				options.body = JSON.stringify(payload);
			}
			return fetch(url, options)
				.then(function (response) {
					return parseJsonSafely(response).then(function (body) {
						return {
							ok: response.ok,
							status: response.status,
							csrfUnavailable: false,
							body: body
						};
					});
				})
				.catch(function () {
					return {
						ok: false,
						status: 0,
						csrfUnavailable: false,
						body: null
					};
				});
		});
	}

	function errorCodeOf(body) {
		if (body && body.errorDetail && typeof body.errorDetail.code === 'string') {
			return body.errorDetail.code;
		}
		return '';
	}

	function errorReasonOf(body) {
		if (body && body.errorDetail && typeof body.errorDetail.reason === 'string') {
			return body.errorDetail.reason.trim();
		}
		return '';
	}

	function handleCommonFailure(result, context) {
		if (result.csrfUnavailable) {
			showError('보안 토큰을 불러오지 못했습니다. 잠시 후 다시 시도해 주세요.', true);
			return true;
		}
		var code = errorCodeOf(result.body);

		if (result.status === 401 && context !== 'login') {
			clearSensitiveInputs();
			setState(STATES.ANONYMOUS, el.loginId);
			showError(ERROR_MESSAGES['CMN-VAL-003'], false);
			fetchCsrfToken();
			return true;
		}
		if (result.status === 403 && code === 'AUT-APP-012') {
			clearSensitiveInputs();
			setState(STATES.OTP_PENDING, el.otpCode);
			showError(ERROR_MESSAGES['AUT-APP-012'], false);
			fetchCsrfToken();
			return true;
		}
		if (result.status === 403 && code === 'AUT-APP-008') {
			clearSensitiveInputs();
			setState(STATES.PASSWORD_CHANGE_REQUIRED, el.currentPassword);
			showError(ERROR_MESSAGES['AUT-APP-008'], false);
			fetchCsrfToken();
			return true;
		}
		if (result.status === 403 && code === 'CMN-DOM-001') {
			showError(ERROR_MESSAGES['CMN-DOM-001'], false);
			fetchCsrfToken();
			return true;
		}
		return false;
	}

	function messageFor(code, fallback) {
		if (code && Object.prototype.hasOwnProperty.call(ERROR_MESSAGES, code)) {
			return ERROR_MESSAGES[code];
		}
		return fallback;
	}

	function handleLoginSubmit(event) {
		event.preventDefault();
		if (busy) {
			return;
		}
		clearMessages();

		var loginId = el.loginId.value.trim();
		var password = el.loginPassword.value;
		if (!loginId) {
			showError('아이디를 입력해 주세요.', false);
			el.loginId.focus();
			return;
		}
		if (!password) {
			showError('비밀번호를 입력해 주세요.', false);
			el.loginPassword.focus();
			return;
		}

		setBusy(true);
		postJson(ENDPOINTS.login, { loginId: loginId, password: password })
			.then(function (result) {
				el.loginPassword.value = '';
				if (result.ok) {
					setState(STATES.OTP_PENDING, el.otpCode);
					showStatus('1차 비밀번호 확인을 마쳤습니다. 인증 앱의 6자리 코드를 입력해 주세요.', false);
					return fetchCsrfToken();
				}
				if (handleCommonFailure(result, 'login')) {
					return null;
				}
				var code = errorCodeOf(result.body);
				if (result.status === 400 && code === 'CMN-VAL-001') {
					showError('아이디와 비밀번호를 올바르게 입력해 주세요.', false);
				} else {
					showError(messageFor(code, ERROR_MESSAGES['CMN-INFRA-001']), false);
				}
				el.loginPassword.focus();
				return null;
			})
			.finally(function () {
				setBusy(false);
			});
	}

	function handleOtpSubmit(event) {
		event.preventDefault();
		if (busy) {
			return;
		}
		clearMessages();

		var codeValue = el.otpCode.value.trim();
		if (!codeValue) {
			showError('인증 앱에 표시된 6자리 숫자를 입력해 주세요.', false);
			el.otpCode.focus();
			return;
		}

		setBusy(true);
		postJson(ENDPOINTS.otp, { code: codeValue })
			.then(function (result) {
				el.otpCode.value = '';
				if (result.ok) {
					var required = Boolean(result.body && result.body.data && result.body.data.passwordChangeRequired);
					if (required) {
						setState(STATES.PASSWORD_CHANGE_REQUIRED, el.currentPassword);
						showStatus('2차 인증을 마쳤습니다. 계속 진행하려면 비밀번호를 변경해 주세요.', false);
					} else {
						setState(STATES.AUTHENTICATED, el.openPasswordChange);
						showStatus('운영자 로그인을 완료했습니다.', true);
					}
					return fetchCsrfToken();
				}
				if (handleCommonFailure(result, 'otp')) {
					return null;
				}
				var code = errorCodeOf(result.body);
				if (result.status === 400 && code === 'CMN-VAL-001') {
					showError('인증 앱에 표시된 6자리 숫자를 입력해 주세요.', false);
				} else {
					showError(messageFor(code, ERROR_MESSAGES['CMN-INFRA-001']), false);
				}
				el.otpCode.focus();
				return null;
			})
			.finally(function () {
				setBusy(false);
			});
	}

	function handlePasswordSubmit(event) {
		event.preventDefault();
		if (busy) {
			return;
		}
		clearMessages();

		var currentPassword = el.currentPassword.value;
		var newPassword = el.newPassword.value;
		var confirmPassword = el.confirmPassword.value;

		if (!currentPassword) {
			showError('현재 비밀번호를 입력해 주세요.', false);
			el.currentPassword.focus();
			return;
		}
		if (!newPassword) {
			showError('새 비밀번호를 입력해 주세요.', false);
			el.newPassword.focus();
			return;
		}
		if (newPassword !== confirmPassword) {
			showError('새 비밀번호와 새 비밀번호 확인이 일치하지 않습니다.', false);
			el.confirmPassword.value = '';
			updatePasswordChecklist();
			el.confirmPassword.focus();
			return;
		}

		setBusy(true);
		postJson(ENDPOINTS.password, {
			currentPassword: currentPassword,
			newPassword: newPassword
		})
			.then(function (result) {
				if (result.ok) {
					clearSensitiveInputs();
					setState(STATES.AUTHENTICATED, el.openPasswordChange);
					showStatus('비밀번호를 변경했습니다. 새 세션으로 전환되었습니다.', true);
					return fetchCsrfToken();
				}
				if (handleCommonFailure(result, 'password')) {
					return null;
				}
				var code = errorCodeOf(result.body);
				if (code === 'AUT-APP-009') {
					el.currentPassword.value = '';
					showError(ERROR_MESSAGES['AUT-APP-009'], false);
					el.currentPassword.focus();
				} else if (code === 'AUT-VAL-005') {
					el.confirmPassword.value = '';
					updatePasswordChecklist();
					var reason = errorReasonOf(result.body);
					var detail = reason ? ERROR_MESSAGES['AUT-VAL-005'] + '\n사유: ' + reason : ERROR_MESSAGES['AUT-VAL-005'];
					showError(detail, false);
					el.newPassword.focus();
				} else if (code === 'AUT-APP-010') {
					el.newPassword.value = '';
					el.confirmPassword.value = '';
					updatePasswordChecklist();
					showError(ERROR_MESSAGES['AUT-APP-010'], false);
					el.newPassword.focus();
				} else if (code === 'AUT-APP-002') {
					clearSensitiveInputs();
					showError(ERROR_MESSAGES['AUT-APP-002'], false);
				} else {
					showError(messageFor(code, ERROR_MESSAGES['CMN-INFRA-001']), false);
				}
				return null;
			})
			.finally(function () {
				setBusy(false);
			});
	}

	function handleLogoutClick() {
		if (busy) {
			return;
		}
		clearMessages();
		setBusy(true);
		postJson(ENDPOINTS.logout)
			.then(function (result) {
				if (result.ok) {
					clearSensitiveInputs();
					setState(STATES.ANONYMOUS, el.loginId);
					showStatus('로그아웃했습니다.', true);
					return fetchCsrfToken();
				}
				if (handleCommonFailure(result, 'logout')) {
					return null;
				}
				var code = errorCodeOf(result.body);
				showError(messageFor(code, ERROR_MESSAGES['CMN-INFRA-001']), false);
				return null;
			})
			.finally(function () {
				setBusy(false);
			});
	}

	function bindEvents() {
		el.loginForm.addEventListener('submit', handleLoginSubmit);
		el.otpForm.addEventListener('submit', handleOtpSubmit);
		el.passwordForm.addEventListener('submit', handlePasswordSubmit);
		el.otpLogout.addEventListener('click', handleLogoutClick);
		el.passwordLogout.addEventListener('click', handleLogoutClick);
		el.doneLogout.addEventListener('click', handleLogoutClick);

		el.openPasswordChange.addEventListener('click', function () {
			if (currentState !== STATES.AUTHENTICATED) {
				return;
			}
			clearMessages();
			clearSensitiveInputs();
			setState(STATES.PASSWORD_CHANGE_VOLUNTARY, el.currentPassword);
		});

		el.passwordCancel.addEventListener('click', function () {
			if (currentState !== STATES.PASSWORD_CHANGE_VOLUNTARY) {
				return;
			}
			clearMessages();
			clearSensitiveInputs();
			setState(STATES.AUTHENTICATED, el.openPasswordChange);
		});

		el.csrfRetryButton.addEventListener('click', function () {
			if (busy) {
				return;
			}
			setBusy(true);
			fetchCsrfToken()
				.then(function (ok) {
					if (ok) {
						showStatus('보안 토큰을 다시 불러왔습니다. 요청을 계속 진행해 주세요.', false);
					} else {
						showError('보안 토큰을 불러오지 못했습니다. 잠시 후 다시 시도해 주세요.', true);
					}
				})
				.finally(function () {
					setBusy(false);
				});
		});

		el.newPassword.addEventListener('input', updatePasswordChecklist);
		el.confirmPassword.addEventListener('input', updatePasswordChecklist);

		window.addEventListener('pageshow', function (event) {
			if (event.persisted) {
				clearSensitiveInputs();
				window.location.reload();
			}
		});
	}

	function init() {
		var initialState = resolveInitialState(document.body.dataset.initialState);
		clearSensitiveInputs();
		setState(initialState, null);
		bindEvents();
		fetchCsrfToken().then(function (ok) {
			if (!ok) {
				showError('보안 토큰을 불러오지 못했습니다. 잠시 후 다시 시도해 주세요.', true);
			}
		});
	}

	init();
}());
