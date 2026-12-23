package com.dnd.qello.auth.web;

// 운영자 로그인 웹 화면(GET /admin/login)이 초기 렌더링에 사용하는 세션 단계.
//
// 서버 SecurityContext의 권한만 고정 열거값 4종으로 투영한다. 알 수 없는 권한이나
// 비운영자 권한은 항상 ANONYMOUS로 내려(fail-closed) 제한 세션을 완료 화면으로 오분류하지 않는다.
public enum OperatorWebSessionState {

	ANONYMOUS("anonymous"), OTP_PENDING("otp-pending"), PASSWORD_CHANGE_REQUIRED(
			"password-change-required"), AUTHENTICATED("authenticated");

	private final String attributeValue;

	OperatorWebSessionState(String attributeValue) {
		this.attributeValue = attributeValue;
	}

	public String attributeValue() {
		return attributeValue;
	}

	public static OperatorWebSessionState fromCurrentContext() {
		if (OperatorAccessContext.currentOperatorId() == null) {
			return ANONYMOUS;
		}
		if (OperatorAccessContext.isOtpPendingSession()) {
			return OTP_PENDING;
		}
		if (OperatorAccessContext.isPasswordChangeSession()) {
			return PASSWORD_CHANGE_REQUIRED;
		}
		if (OperatorAccessContext.isFullOperatorSession()) {
			return AUTHENTICATED;
		}
		return ANONYMOUS;
	}
}
