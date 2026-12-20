# D-8(#393): 위치정보시스템 서버 백신. ClamAV 1.4 설치·시그니처 갱신·일일 검사를 SSM 문서가
# 호스트에 적용하고, State Manager association이 이 인스턴스에 매일 다시 적용한다.
# user_data는 ignore_changes 대상이라 기존 인스턴스에 다시 실행되지 않아 이 경로를 쓴다.

locals {
  # SSM은 빈 문자열 원소가 있는 runCommand를 거부할 수 있어 빈 줄을 제거한다.
  # configure.sh는 빈 줄 없이 작성하며 heredoc 본문도 같은 규칙을 따른다.
  antivirus_script_lines = compact(split("\n", file("${path.module}/antivirus/configure.sh")))
}

resource "aws_ssm_document" "antivirus" {
  count = var.enable_antivirus ? 1 : 0

  name            = "${var.project_prefix}-${var.name}-antivirus"
  document_type   = "Command"
  document_format = "JSON"

  # 입력 파라미터를 두지 않는다. 문서는 root로 실행되므로 실행 시점에 바뀌는 입력을 받지 않는다.
  content = jsonencode({
    schemaVersion = "2.2"
    description   = "ClamAV 1.4 install, update and daily scan for the location information server (D-8)."
    mainSteps = [
      {
        action = "aws:runShellScript"
        name   = "configureAntivirus"
        inputs = {
          timeoutSeconds = "3600"
          runCommand     = local.antivirus_script_lines
        }
      }
    ]
  })

  tags = var.tags
}

# SECURITY-EXCEPTION
# 이유: 명시한 EC2도 UpdateAssociation 인가 대상이다. EC2를 한 대로 제한해도 공유 정책의
#       문서 접두사와 association/* 범위는 남는다(D-8-R2 §5).
# 범위: 이 association의 대상과, bootstrap 정책이 association/*에 주는 Update·Delete·Describe 권한
# 보완 통제: targets를 이 모듈 안에서 인스턴스 ID 하나로 고정하고 변수로 노출하지 않는다.
#            작성자가 아닌 사람의 PR 승인, 보호 workflow와 plan 해시 대조, Environment 승인
# 소유자: tkv00
# 만료일: 2027-05-15
# 추적: #393 D-8 SEC-X-01
resource "aws_ssm_association" "antivirus" {
  count = var.enable_antivirus ? 1 : 0

  name             = aws_ssm_document.antivirus[0].name
  association_name = "${var.project_prefix}-${var.name}-antivirus"
  # #413 A의 부분 적용 복구 중에는 최신 문서와 연결 버전이 다르다.
  # 2026-12-31 재검토. B에서 임시 분기·사전조건·검증용 출력을 함께 제거한다.
  document_version = coalesce(var.antivirus_recovery_document_version, aws_ssm_document.antivirus[0].latest_version)

  # 예상과 다른 문서 이력에 복구용 고정을 적용하지 않는다.
  lifecycle {
    precondition {
      condition     = var.antivirus_recovery_document_version == null || aws_ssm_document.antivirus[0].latest_version == "2"
      error_message = "복구용 버전 1은 최신 백신 문서가 2일 때만 유지할 수 있다."
    }
  }

  targets {
    key    = "InstanceIds"
    values = [aws_instance.this.id]
  }

  # 06:00 KST. State Manager cron을 UTC로 해석한다고 가정한 값이며 D-8 §1에서 ASSUMED로 남아 있다.
  # apply 후 첫 정기 실행 시각이 06:00 KST와 다르면 이 표현식을 고친다.
  schedule_expression = "cron(0 21 * * ? *)"
  # false: 생성·변경 직후 한 번 실행하고 이후 일정마다 다시 실행한다.
  apply_only_at_cron_interval = false

  max_concurrency = "1"
  max_errors      = "0"
  # 판정 실패(exit 1)가 콘솔 규정 준수 항목에서 눈에 띄도록 HIGH로 둔다.
  compliance_severity = "HIGH"

  # association에는 태그를 붙이지 않는다. 생성 시 태깅은 ssm:AddTagsToResource를 추가로 평가해
  # 태그 조건 우회 경로를 열기 때문이다(D-8 §5.2 대안 B).
}

output "antivirus_association_document_version" {
  description = "#413 A에서 호출부의 고정 누락을 검사하는 모듈 내부 출력. 백신 비활성 시 null이며 B에서 제거한다."
  value       = one(aws_ssm_association.antivirus[*].document_version)
}
