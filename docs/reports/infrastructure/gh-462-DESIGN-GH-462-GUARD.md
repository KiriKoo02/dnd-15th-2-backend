# Infrastructure Design Report: DESIGN-GH-462-GUARD

> Created at: `2026-12-29T19:16:46+09:00`
> GitHub Issue: `#462`
> Status: APPROVED_FOR_BUILD — 재발 방지와 읽기 전용 진단에 한정

## 근거와 범위

2026-12-29 Byuntil의 #461 최신 커밋 ce12fb54 승인 및 사용자의 #462 구현·격리 시험 승인에 근거한다. [DESIGN-GH-460-MOUNT](gh-460-DESIGN-GH-460-MOUNT.md)의 보안·비용 검토, 대안, 복구 조건을 계승한다. 실제 복구와 경로 변경은 BLOCKED다.

- infra/modules/app-server/user_data.sh.tftpl 내장 런타임만 수정한다. 동일한 단일 설정을 재게시하지 않는다. 기존 마운트나 파일 이상 시 앱을 변경하기 전에 중단한다. 기존 병행 보존과 최초 설치를 지원한다. 복구 전후의 읽기 전용 판정은 배포와 같은 검증 기준을 사용한다.
- PushSecretDeploymentIntegrationTest.java, 시험 계획과 보고서, 운영자 절차를 포함한다. Terraform 리소스, DB, 인증·라우팅, AWS 권한, 기존 워크플로는 변경하지 않는다. 추가 상시 비용을 유발하는 자원은 만들지 않는다.
- 변경 위험 HIGH. 실행 중인 서비스는 그대로지만 기존 불일치가 있으면 이후 배포와 롤백이 차단될 수 있다. 현재 경로의 정합성과 긴급 배포·복구 수단이 확인되기 전에는 병합하지 않는다. 배포 전에는 코드만 되돌린다. 실제 분기 경로 없이 재시작하지 않는다.
