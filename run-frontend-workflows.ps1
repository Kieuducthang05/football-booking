$ErrorActionPreference = "Stop"

$ProjectRoot = $PSScriptRoot
$WorkflowDirectory = Join-Path $ProjectRoot "frontend-workflows"
$LogDirectory = Join-Path $ProjectRoot "codex-workflow-logs"

New-Item -ItemType Directory -Force -Path $LogDirectory | Out-Null

$Workflows = Get-ChildItem `
    -Path $WorkflowDirectory `
    -Filter "*.md" |
    Where-Object {
        $_.Name -match '^\d{2}-'
    } |
    Sort-Object Name

if ($Workflows.Count -eq 0) {
    throw "Không tìm thấy workflow trong $WorkflowDirectory"
}

Set-Location $ProjectRoot

foreach ($Workflow in $Workflows) {
    $WorkflowName = $Workflow.BaseName
    $LogFile = Join-Path $LogDirectory "$WorkflowName.log"
    $ResultFile = Join-Path $LogDirectory "$WorkflowName-result.md"

    Write-Host ""
    Write-Host "========================================"
    Write-Host "Đang chạy: $($Workflow.Name)"
    Write-Host "========================================"

    $Prompt = @"
Thực hiện workflow trong file:
$($Workflow.FullName)

Quy tắc:
- Đọc AGENTS.md, openapi.json và source code hiện tại trước khi sửa.
- Chỉ thực hiện đúng phạm vi của workflow này.
- Không tự thêm endpoint không tồn tại.
- Không refactor ngoài phạm vi.
- Tái sử dụng code hiện có.
- Chạy build, lint và test liên quan.
- Cập nhật checklist trong file workflow sau khi xác minh thực tế.
- Không đánh dấu checklist hoàn thành nếu chưa kiểm tra được.
- Không tự commit Git.
- Kết quả cuối chỉ gồm:
  1. file đã thay đổi;
  2. lệnh kiểm tra đã chạy;
  3. kết quả pass/fail;
  4. việc còn thiếu.
"@

    codex exec `
        --sandbox workspace-write `
        --ephemeral `
        --output-last-message $ResultFile `
        $Prompt 2>&1 |
        Tee-Object -FilePath $LogFile

    if ($LASTEXITCODE -ne 0) {
        Write-Error "Workflow $($Workflow.Name) thất bại. Xem log: $LogFile"
        exit 1
    }

    Write-Host "Kiểm tra Git diff..."

    git diff --check

    if ($LASTEXITCODE -ne 0) {
        Write-Error "Git diff check thất bại tại $($Workflow.Name)"
        exit 1
    }

    $ChangedFiles = git status --porcelain

    if ([string]::IsNullOrWhiteSpace($ChangedFiles)) {
        Write-Warning "Workflow không tạo thay đổi: $($Workflow.Name)"
        continue
    }

    git add .

    git commit -m "feat(frontend): complete $WorkflowName"

    if ($LASTEXITCODE -ne 0) {
        Write-Error "Không commit được workflow $($Workflow.Name)"
        exit 1
    }

    Write-Host "Hoàn thành và commit: $($Workflow.Name)"
}

Write-Host ""
Write-Host "Tất cả workflow đã chạy xong."