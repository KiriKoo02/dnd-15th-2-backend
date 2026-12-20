# D-8-R2 §5 (#413). 공유 정책을 넓히면 수동 담당 역할에도 같은 권한이 생긴다.
# 이 스택은 Apply 역할의 이 인라인 정책만 소유한다. 같은 이름의 기존 정책은 덮어쓰므로
# 적용 전 다른 소유자가 없고 기존 연결 대상이 이 인스턴스와 같은지 대조한다.
resource "aws_iam_role_policy" "antivirus_update_target" {
  name = "${var.project_prefix}-${var.name}-antivirus-update-target"
  role = "${var.project_prefix}-infra-apply"

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect   = "Allow"
      Action   = "ssm:UpdateAssociation"
      Resource = "arn:aws:ec2:${var.aws_region}:${data.aws_caller_identity.current.account_id}:instance/${module.app_server.instance_id}"
    }]
  })

  # 이름이나 태그를 바꿔 다른 환경의 역할을 선택하거나 리소스 범위를 넓힐 수 없게 한다.
  # 미확정 값은 Plan에서 검사가 보류될 수 있으므로 별도 검토에서 중단한다.
  lifecycle {
    precondition {
      condition = (
        var.project_prefix == "qello-dev" && var.name == "test-server" &&
        var.aws_region == "ap-northeast-2" &&
        lookup(var.tags, "Project", "") == "qello" &&
        lookup(var.tags, "Environment", "") == "dev" &&
        lookup(var.tags, "ManagedBy", "") == "terraform"
      )
      error_message = "백신 권한은 서울 리전의 Terraform 관리 dev test-server로 한정한다."
    }

    precondition {
      condition = (
        startswith(data.aws_caller_identity.current.arn, "arn:aws:") &&
        can(regex("^[0-9]{12}$", data.aws_caller_identity.current.account_id)) &&
        can(regex("^i-[0-9a-f]{17}$", module.app_server.instance_id))
      )
      error_message = "백신 권한에는 AWS 상용 파티션의 현재 계정과 단일 EC2 인스턴스 ID가 필요하다."
    }
  }
}
