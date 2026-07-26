# Workflow mở rộng chức năng đăng ký chủ sân

## 1. Mục tiêu

Nâng cấp chức năng **Trở thành chủ sân** hiện tại để người dùng có thể:

- Khai báo đầy đủ thông tin cơ sở kinh doanh.
- Nhập địa chỉ cụ thể theo từng cấp hành chính.
- Cung cấp đường dẫn Google Maps của sân/cơ sở.
- Gửi minh chứng bằng một trong hai cách:
  - Tải tệp trực tiếp từ thiết bị.
  - Nhập đường dẫn tới tài liệu được lưu bên ngoài.
- Xem lại, xóa hoặc thay thế minh chứng trước khi gửi.
- Theo dõi trạng thái xét duyệt và xem lý do bị từ chối.

---

## 2. Hiện trạng trong dự án

Form hiện tại chỉ có:

1. `businessName` – tên cơ sở kinh doanh.
2. `contactPhone` – số điện thoại liên hệ.
3. `verificationDocuments` – danh sách chuỗi URL HTTPS.

Backend hiện chưa có API nhận `MultipartFile`. Cấu hình multipart đã tồn tại:

- Tối đa một tệp: `5MB`.
- Tối đa một request: `6MB`.

Vì vậy có thể bổ sung chức năng upload mà không cần thay đổi kiến trúc toàn bộ dự án.

---

## 3. Các trường đề xuất

### 3.1. Thông tin cơ sở

| Trường | Bắt buộc | Gợi ý validation |
|---|---:|---|
| Tên cơ sở kinh doanh | Có | 2–150 ký tự |
| Tên người đại diện | Có | 2–100 ký tự |
| Số điện thoại liên hệ | Có | Chuẩn hóa về E.164 |
| Email liên hệ | Có | Email hợp lệ, tối đa 150 ký tự |
| Mô tả cơ sở | Không | Tối đa 1.000 ký tự |

Nên lưu tên người đại diện và email vào hồ sơ đăng ký, kể cả khi đã tồn tại trong bảng `users`, để lưu lại đúng thông tin tại thời điểm gửi hồ sơ.

### 3.2. Địa chỉ

| Trường | Bắt buộc | Gợi ý validation |
|---|---:|---|
| Số nhà, tên đường/thôn/xóm | Có | 5–255 ký tự |
| Phường/xã | Có | 2–100 ký tự |
| Quận/huyện | Có | 2–100 ký tự |
| Tỉnh/thành phố | Có | 2–100 ký tự |
| Link Google Maps | Có | URL HTTPS thuộc Google Maps |
| Ghi chú đường đi | Không | Tối đa 500 ký tự |

Phiên bản đầu chỉ cần lưu `googleMapsUrl`. Không nên cố tự động lấy kinh độ/vĩ độ từ link rút gọn nếu chưa tích hợp Google Maps API.

### 3.3. Minh chứng

Mỗi minh chứng có các thuộc tính:

| Trường | Ý nghĩa |
|---|---|
| `sourceType` | `FILE` hoặc `LINK` |
| `category` | Loại minh chứng |
| `title` | Tên hiển thị do người dùng nhập |
| `fileId` | ID tệp đã upload, chỉ dùng với `FILE` |
| `externalUrl` | URL bên ngoài, chỉ dùng với `LINK` |

Các loại minh chứng gợi ý:

- `BUSINESS_LICENSE` – giấy phép kinh doanh.
- `FIELD_OWNERSHIP` – giấy tờ sở hữu sân.
- `LEASE_CONTRACT` – hợp đồng thuê địa điểm.
- `IDENTITY_DOCUMENT` – giấy tờ người đại diện.
- `FIELD_PHOTO` – ảnh thực tế sân.
- `OTHER` – tài liệu khác.

Quy tắc đề xuất:

- Tối thiểu 1, tối đa 10 minh chứng.
- Chấp nhận tệp `PDF`, `JPG`, `JPEG`, `PNG`.
- Tối đa 5 MB cho mỗi tệp.
- Không cho phép hai minh chứng trùng cùng một URL hoặc cùng một `fileId`.

---

## 4. Workflow người dùng

```mermaid
flowchart TD
    A[Khách hàng đăng nhập] --> B[Mở trang Trở thành chủ sân]
    B --> C{Đã có hồ sơ gần nhất?}
    C -->|Không có| D[Bước 1: Thông tin cơ sở]
    C -->|PENDING| E[Xem hồ sơ đang chờ duyệt]
    C -->|APPROVED| F[Đi tới trang quản lý chủ sân]
    C -->|REJECTED hoặc CANCELLED| G[Xem kết quả và đăng ký lại]
    G --> D

    D --> H[Bước 2: Địa chỉ và Google Maps]
    H --> I[Bước 3: Thêm minh chứng]
    I --> J{Nguồn minh chứng}
    J -->|Tệp từ thiết bị| K[Chọn tệp và upload]
    J -->|Đường dẫn| L[Nhập URL HTTPS]
    K --> M[Nhận fileId và hiển thị bản xem trước]
    L --> N[Kiểm tra URL và thêm vào danh sách]
    M --> O[Bước 4: Kiểm tra toàn bộ hồ sơ]
    N --> O
    O --> P{Người dùng xác nhận?}
    P -->|Chưa| D
    P -->|Có| Q[Gửi hồ sơ đăng ký]
    Q --> R[Backend tạo owner request trạng thái PENDING]
    R --> E

    E --> S{Admin xử lý}
    S -->|Phê duyệt| T[Chuyển role thành OWNER]
    S -->|Từ chối| U[Lưu lý do từ chối]
    S -->|Chưa xử lý| E
```

---

## 5. Thiết kế giao diện form

### Bước 1 – Thông tin cơ sở

- Tên cơ sở kinh doanh.
- Tên người đại diện.
- Số điện thoại.
- Email liên hệ.
- Mô tả ngắn.
- Nút **Tiếp tục** chỉ bật khi các trường bắt buộc hợp lệ.

### Bước 2 – Địa chỉ và vị trí

- Địa chỉ cụ thể.
- Phường/xã.
- Quận/huyện.
- Tỉnh/thành phố.
- Link Google Maps.
- Nút **Mở link kiểm tra** mở tab mới.
- Có thể hiển thị chuỗi địa chỉ hoàn chỉnh để người dùng kiểm tra.

### Bước 3 – Minh chứng

Giao diện gồm hai tab hoặc hai nút:

#### Tải tệp từ thiết bị

1. Người dùng chọn loại minh chứng.
2. Nhập tên mô tả nếu cần.
3. Chọn tệp.
4. Frontend kiểm tra định dạng và dung lượng.
5. Gọi API upload.
6. Hiển thị:
   - Tên tệp.
   - Dung lượng.
   - Trạng thái upload.
   - Nút xem hoặc tải xuống.
   - Nút xóa.

#### Thêm bằng đường dẫn

1. Người dùng chọn loại minh chứng.
2. Nhập tên tài liệu.
3. Nhập URL HTTPS.
4. Nhấn **Thêm đường dẫn**.
5. Hiển thị URL cùng nút mở tab mới và nút xóa.

### Bước 4 – Kiểm tra và gửi

Hiển thị lại toàn bộ:

- Thông tin cơ sở.
- Địa chỉ đầy đủ.
- Google Maps.
- Danh sách minh chứng.
- Checkbox xác nhận thông tin là chính xác.
- Nút **Gửi yêu cầu xét duyệt**.

Không cho phép gửi khi vẫn còn tệp đang upload hoặc upload thất bại.

---

## 6. Workflow upload tệp đề xuất

Nên upload từng tệp trước khi gửi hồ sơ chính.

```mermaid
sequenceDiagram
    participant U as Người dùng
    participant FE as React Frontend
    participant API as Spring Boot API
    participant DB as PostgreSQL
    participant FS as File Storage

    U->>FE: Chọn tệp từ thiết bị
    FE->>FE: Kiểm tra định dạng và dung lượng
    FE->>API: POST /api/owner-request-files multipart/form-data
    API->>API: Kiểm tra quyền CUSTOMER
    API->>API: Kiểm tra MIME, phần mở rộng và kích thước
    API->>FS: Lưu tệp bằng tên UUID
    API->>DB: Tạo bản ghi tệp TEMPORARY
    DB-->>API: fileId
    API-->>FE: Metadata và fileId
    FE-->>U: Hiển thị upload thành công

    U->>FE: Nhấn gửi hồ sơ
    FE->>API: POST /api/owner-requests cùng fileId
    API->>DB: Kiểm tra fileId thuộc đúng người dùng
    API->>DB: Tạo owner_request
    API->>DB: Gắn tệp vào owner_request
    API-->>FE: Hồ sơ PENDING
```

### Vì sao không gửi toàn bộ form và nhiều tệp trong một request?

- Có thể hiển thị tiến trình upload từng tệp.
- Một tệp lỗi không làm mất toàn bộ form.
- Người dùng có thể xóa hoặc upload lại.
- Request tạo hồ sơ vẫn là JSON đơn giản.
- Giới hạn `max-request-size: 6MB` hiện tại vẫn phù hợp khi mỗi request chỉ upload một tệp.

---

## 7. Thiết kế database

### 7.1. Migration mới

Tạo migration:

```text
V13__extend_owner_requests_and_create_verification_documents.sql
```

### 7.2. Mở rộng bảng `owner_requests`

Thêm các cột:

```sql
ALTER TABLE owner_requests
    ADD COLUMN representative_name VARCHAR(100),
    ADD COLUMN contact_email VARCHAR(150),
    ADD COLUMN address_line VARCHAR(255),
    ADD COLUMN ward VARCHAR(100),
    ADD COLUMN district VARCHAR(100),
    ADD COLUMN city VARCHAR(100),
    ADD COLUMN google_maps_url VARCHAR(2048),
    ADD COLUMN location_note VARCHAR(500),
    ADD COLUMN business_description VARCHAR(1000);
```

Khi migration dữ liệu cũ, ban đầu có thể cho các cột mới nullable. Sau khi cập nhật dữ liệu hoặc nếu môi trường chưa có dữ liệu thật, có thể đặt `NOT NULL` cho các trường bắt buộc.

### 7.3. Không tiếp tục dùng `verification_documents JSONB`

Nên tạo bảng riêng để quản lý metadata, quyền sở hữu và vòng đời tệp:

```sql
CREATE TABLE owner_request_evidences (
    id BIGSERIAL PRIMARY KEY,
    owner_request_id BIGINT,
    uploaded_by BIGINT NOT NULL,
    source_type VARCHAR(10) NOT NULL,
    category VARCHAR(30) NOT NULL,
    title VARCHAR(150),
    original_file_name VARCHAR(255),
    content_type VARCHAR(100),
    file_size BIGINT,
    storage_key VARCHAR(500),
    external_url VARCHAR(2048),
    status VARCHAR(20) NOT NULL DEFAULT 'TEMPORARY',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    attached_at TIMESTAMPTZ,
    CONSTRAINT fk_owner_evidence_request
        FOREIGN KEY (owner_request_id) REFERENCES owner_requests(id),
    CONSTRAINT fk_owner_evidence_uploader
        FOREIGN KEY (uploaded_by) REFERENCES users(id),
    CONSTRAINT ck_owner_evidence_source_type
        CHECK (source_type IN ('FILE', 'LINK')),
    CONSTRAINT ck_owner_evidence_status
        CHECK (status IN ('TEMPORARY', 'ATTACHED', 'DELETED')),
    CONSTRAINT ck_owner_evidence_source
        CHECK (
            (source_type = 'FILE'
                AND storage_key IS NOT NULL
                AND external_url IS NULL
                AND original_file_name IS NOT NULL
                AND content_type IS NOT NULL
                AND file_size IS NOT NULL)
            OR
            (source_type = 'LINK'
                AND external_url IS NOT NULL
                AND storage_key IS NULL)
        )
);
```

Có thể giữ cột JSONB cũ trong một migration chuyển tiếp, sau đó xóa khi toàn bộ code đã chuyển sang bảng mới.

---

## 8. API đề xuất

### 8.1. Upload tệp

```http
POST /api/owner-request-files
Content-Type: multipart/form-data
Authorization: Bearer <access-token>
```

Form data:

```text
file: <binary>
category: BUSINESS_LICENSE
```

Response:

```json
{
  "id": 25,
  "sourceType": "FILE",
  "category": "BUSINESS_LICENSE",
  "originalFileName": "giay-phep-kinh-doanh.pdf",
  "contentType": "application/pdf",
  "fileSize": 823422,
  "status": "TEMPORARY",
  "createdAt": "2026-07-26T14:00:00Z"
}
```

### 8.2. Xóa tệp tạm

```http
DELETE /api/owner-request-files/{fileId}
```

Chỉ người đã upload tệp và khi tệp chưa gắn với hồ sơ mới được xóa.

### 8.3. Xem hoặc tải tệp

```http
GET /api/owner-request-files/{fileId}/content
```

Quyền truy cập:

- Người upload tệp.
- Admin.

Không trả về `storageKey` hoặc đường dẫn vật lý trong response công khai.

### 8.4. Gửi hồ sơ

```http
POST /api/owner-requests
Content-Type: application/json
```

Payload đề xuất:

```json
{
  "businessName": "Sân bóng Thành Công",
  "representativeName": "Nguyễn Văn A",
  "contactPhone": "+84901234567",
  "contactEmail": "contact@example.com",
  "businessDescription": "Cụm sân bóng đá cỏ nhân tạo.",
  "addressLine": "Số 10 đường ABC",
  "ward": "Phường Thành Công",
  "district": "Quận Ba Đình",
  "city": "Hà Nội",
  "googleMapsUrl": "https://maps.app.goo.gl/example",
  "locationNote": "Đi vào ngõ bên cạnh trường học.",
  "evidences": [
    {
      "sourceType": "FILE",
      "category": "BUSINESS_LICENSE",
      "title": "Giấy phép kinh doanh",
      "fileId": 25
    },
    {
      "sourceType": "LINK",
      "category": "FIELD_PHOTO",
      "title": "Album ảnh sân",
      "externalUrl": "https://drive.google.com/example"
    }
  ]
}
```

### 8.5. API admin

Nên tách danh sách và chi tiết:

```http
GET /api/admin/owner-requests?status=PENDING
GET /api/admin/owner-requests/{requestId}
PATCH /api/admin/owner-requests/{requestId}/approve
PATCH /api/admin/owner-requests/{requestId}/reject
```

Trang danh sách chỉ hiển thị thông tin tóm tắt. Trang chi tiết hiển thị địa chỉ, Google Maps và toàn bộ minh chứng.

---

## 9. Backend cần thay đổi

### Các file hiện có

- `owner/api/CreateOwnerRequestRequest.java`
- `owner/api/OwnerRequestResponse.java`
- `owner/application/OwnerRequestService.java`
- `owner/domain/OwnerRequest.java`
- `owner/api/AdminOwnerRequestController.java`
- `owner/api/OwnerRequestController.java`
- `config/security/SecurityConfig.java`
- `owner/OwnerRequestIntegrationTests.java`

### Các file nên tạo mới

```text
owner/api/UploadOwnerEvidenceResponse.java
owner/api/CreateOwnerEvidenceRequest.java
owner/api/OwnerEvidenceResponse.java
owner/api/OwnerEvidenceController.java
owner/domain/OwnerRequestEvidence.java
owner/domain/EvidenceSourceType.java
owner/domain/EvidenceCategory.java
owner/domain/EvidenceStatus.java
owner/infrastructure/OwnerRequestEvidenceRepository.java
owner/application/OwnerEvidenceService.java
storage/FileStorageService.java
storage/LocalFileStorageService.java
storage/FileStorageProperties.java
```

### Logic trong `OwnerRequestService.create()`

1. Kiểm tra user là `CUSTOMER`.
2. Kiểm tra chưa có hồ sơ `PENDING`.
3. Chuẩn hóa các trường văn bản.
4. Kiểm tra link Google Maps.
5. Kiểm tra có từ 1 đến 10 minh chứng.
6. Với minh chứng `FILE`:
   - `fileId` tồn tại.
   - Thuộc đúng user hiện tại.
   - Trạng thái `TEMPORARY`.
   - Chưa gắn với hồ sơ khác.
7. Với minh chứng `LINK`:
   - Là URL HTTPS hợp lệ.
8. Tạo `OwnerRequest`.
9. Gắn các tệp vào hồ sơ và chuyển trạng thái sang `ATTACHED`.
10. Gửi event thông báo cho admin.
11. Trả về response đầy đủ.

Toàn bộ bước 6–9 phải chạy trong cùng transaction database.

---

## 10. Frontend cần thay đổi

### Các file hiện có

- `features/owner-request/pages/BecomeOwnerPage.tsx`
- `features/owner-request/ownerRequestSchemas.ts`
- `features/owner-request/api/ownerRequestApi.ts`
- `features/owner-request/types/ownerRequestTypes.ts`
- `features/admin/pages/AdminOwnerRequestsPage.tsx`
- `features/admin/types/admin.ts`

### Component nên tạo mới

```text
features/owner-request/components/OwnerBusinessStep.tsx
features/owner-request/components/OwnerAddressStep.tsx
features/owner-request/components/OwnerEvidenceStep.tsx
features/owner-request/components/OwnerRequestReviewStep.tsx
features/owner-request/components/EvidenceUploader.tsx
features/owner-request/components/EvidenceLinkForm.tsx
features/owner-request/components/EvidenceList.tsx
```

### State phía frontend

```ts
interface OwnerRegistrationFormState {
  businessName: string
  representativeName: string
  contactPhone: string
  contactEmail: string
  businessDescription?: string
  addressLine: string
  ward: string
  district: string
  city: string
  googleMapsUrl: string
  locationNote?: string
  evidences: OwnerEvidenceFormItem[]
}
```

Mỗi item upload cần thêm trạng thái giao diện:

```ts
type UploadState = 'UPLOADING' | 'UPLOADED' | 'FAILED'
```

Không đưa item `FAILED` hoặc `UPLOADING` vào payload cuối.

---

## 11. Validation và bảo mật

### Google Maps

- Chỉ nhận URL `https`.
- Chấp nhận các host Google Maps được quy định rõ, ví dụ:
  - `maps.app.goo.gl`
  - `www.google.com`
  - `maps.google.com`
- So sánh host chính xác hoặc kiểm tra subdomain an toàn; không dùng `contains("google.com")`.

### Tệp tải lên

- Kiểm tra kích thước ở cả frontend và backend.
- Kiểm tra MIME thực tế/signature của tệp, không chỉ tin `Content-Type` do trình duyệt gửi.
- Đổi tên tệp lưu trữ thành UUID.
- Không lưu file binary trực tiếp vào PostgreSQL.
- Không lưu file trong thư mục static có thể truy cập công khai.
- Không trả `storageKey` cho frontend.
- Khi tải xuống, dùng `Content-Disposition: attachment` với tên đã được làm sạch.
- Chặn các định dạng thực thi như `.exe`, `.js`, `.html`, `.svg`, `.bat`, `.cmd`.
- Kiểm tra quyền sở hữu để tránh người dùng đọc/xóa file của người khác.
- Có thể bổ sung quét mã độc khi triển khai production.

### Link bên ngoài

- Chỉ nhận URL HTTPS tuyệt đối.
- Backend không tự động tải nội dung từ URL do người dùng nhập.
- Admin mở link trong tab mới với `rel="noopener noreferrer"`.
- Hiển thị cảnh báo rằng tài liệu bên ngoài có thể bị thay đổi hoặc xóa.

### Tệp tạm

- Tệp upload nhưng chưa gửi hồ sơ có trạng thái `TEMPORARY`.
- Tạo job xóa tệp tạm quá 24 giờ.
- Khi xóa, cập nhật database trước hoặc có cơ chế retry nếu storage lỗi.

---

## 12. Workflow xét duyệt của admin

```mermaid
flowchart TD
    A[Admin mở danh sách PENDING] --> B[Chọn một hồ sơ]
    B --> C[Xem thông tin người đại diện]
    C --> D[Xem địa chỉ đầy đủ]
    D --> E[Mở Google Maps trong tab mới]
    E --> F[Xem hoặc tải từng minh chứng]
    F --> G{Thông tin hợp lệ?}
    G -->|Có| H[Phê duyệt]
    H --> I[Hồ sơ thành APPROVED]
    I --> J[User role đổi thành OWNER]
    J --> K[Gửi thông báo cho người dùng]
    G -->|Không| L[Nhập lý do từ chối]
    L --> M[Hồ sơ thành REJECTED]
    M --> K
```

Trang chi tiết admin nên có:

- Thông tin người gửi.
- Thông tin liên hệ.
- Địa chỉ đầy đủ.
- Nút **Mở Google Maps**.
- Danh sách minh chứng với loại, tên, nguồn và dung lượng.
- Nút xem/tải tệp.
- Nút mở đường dẫn bên ngoài.
- Nút phê duyệt.
- Nút từ chối và lý do bắt buộc.

---

## 13. Thứ tự triển khai đề xuất

### Giai đoạn 1 – Database và domain

- [x] Tạo migration V13.
- [x] Thêm trường địa chỉ vào `OwnerRequest`.
- [x] Tạo entity và repository minh chứng.
- [x] Chạy Flyway và xác nhận Hibernate validate thành công.

### Giai đoạn 2 – File storage

- [x] Tạo interface `FileStorageService`.
- [x] Cài đặt lưu local cho môi trường phát triển.
- [x] Tạo API upload, download và delete.
- [x] Thêm kiểm tra quyền sở hữu và loại tệp.

### Giai đoạn 3 – API hồ sơ chủ sân

- [x] Mở rộng request/response DTO.
- [x] Mở rộng validation.
- [x] Gắn tệp tạm vào hồ sơ khi submit.
- [x] Trả metadata minh chứng cho user và admin.

### Giai đoạn 4 – Frontend khách hàng

- [x] Chuyển form thành 4 bước.
- [x] Tạo upload component.
- [x] Thêm form đường dẫn.
- [x] Thêm màn hình kiểm tra trước khi gửi.
- [x] Hiển thị đầy đủ hồ sơ đang chờ hoặc bị từ chối.

### Giai đoạn 5 – Frontend admin

- [x] Tạo trang chi tiết hồ sơ.
- [x] Hiển thị địa chỉ và Google Maps.
- [x] Xem/tải minh chứng.
- [x] Duyệt hoặc từ chối.

### Giai đoạn 6 – Cleanup và vận hành

- [x] Xóa tệp `TEMPORARY` quá hạn.
- [ ] Thêm log upload/download/delete.
- [ ] Quy định thời gian lưu minh chứng đã duyệt hoặc bị từ chối.
- [ ] Cấu hình storage riêng cho production.

---

## 14. Test case bắt buộc

### Backend

- [ ] Customer upload PDF hợp lệ thành công.
- [ ] Customer upload JPG/PNG hợp lệ thành công.
- [ ] Từ chối file lớn hơn 5 MB.
- [ ] Từ chối định dạng không cho phép.
- [ ] Từ chối file có extension hợp lệ nhưng nội dung không đúng MIME.
- [ ] User A không được xem/xóa file của User B.
- [ ] Admin được xem file của hồ sơ.
- [ ] Gửi hồ sơ không có minh chứng bị từ chối.
- [ ] Gửi hơn 10 minh chứng bị từ chối.
- [ ] `fileId` không tồn tại bị từ chối.
- [ ] `fileId` không thuộc user hiện tại bị từ chối.
- [ ] `fileId` đã gắn hồ sơ khác bị từ chối.
- [ ] Link Google Maps không hợp lệ bị từ chối.
- [ ] Link minh chứng dùng HTTP bị từ chối.
- [x] Chỉ một hồ sơ `PENDING` được tồn tại.
- [x] Admin approve đổi role thành `OWNER`.
- [x] Admin reject bắt buộc có lý do.
- [ ] Hai request đồng thời không thể gắn cùng một file vào hai hồ sơ.

### Frontend

- [x] Chuyển bước chỉ khi trường hiện tại hợp lệ.
- [x] Hiển thị lỗi kích thước/định dạng trước khi upload.
- [x] Hiển thị trạng thái đang upload.
- [ ] Cho phép thử lại khi upload lỗi.
- [x] Cho phép xóa tệp đã upload tạm.
- [x] Không gửi khi còn item `UPLOADING`.
- [x] Không gửi khi chưa có minh chứng.
- [x] Mở Google Maps trong tab mới.
- [x] Hiển thị đúng hồ sơ PENDING/APPROVED/REJECTED/CANCELLED.
- [x] Admin xem được tệp và link nhưng không render nội dung nguy hiểm trực tiếp.
- [x] Không hiển thị chuỗi lỗi mã hóa tiếng Việt trên màn hình đăng ký chủ sân.

### Kết quả xác minh ngày 26/07/2026

- [x] Toàn bộ frontend test đạt: 14 test files, 54 test cases.
- [x] Test riêng màn hình đăng ký chủ sân đạt: 5 test cases.
- [x] TypeScript compile và Vite production build thành công.
- [x] Quét mã nguồn màn hình và tài liệu workflow không còn chuỗi lỗi mã hóa tiếng Việt.

---

## 15. Tiêu chí hoàn thành

Chức năng được coi là hoàn thành khi:

1. Customer có thể nhập đầy đủ thông tin cơ sở và địa chỉ.
2. Link Google Maps được validate và hiển thị cho admin.
3. Customer có thể kết hợp cả tệp từ thiết bị và URL bên ngoài trong cùng hồ sơ.
4. Tệp được lưu an toàn và không truy cập công khai bằng đường dẫn vật lý.
5. User chỉ quản lý được tệp do chính mình tải lên.
6. Admin xem được toàn bộ thông tin cần thiết trước khi xét duyệt.
7. Luồng phê duyệt, từ chối, hủy và đăng ký lại vẫn hoạt động.
8. Có test cho validation, phân quyền, upload và xử lý đồng thời.
9. Không làm mất khả năng chạy Flyway và `ddl-auto: validate` của backend.

---

## 16. Phạm vi MVP nên làm trước

Để không làm chức năng quá lớn ngay từ đầu, MVP nên gồm:

- Các trường địa chỉ cụ thể.
- Link Google Maps.
- Upload PDF/JPG/PNG, tối đa 5 MB mỗi tệp.
- Thêm minh chứng bằng URL HTTPS.
- Lưu file local ở môi trường phát triển.
- Trang admin xem và tải file.
- Job xóa file tạm quá hạn.

Các phần có thể làm sau:

- Google Maps Place Picker.
- Tự động lấy latitude/longitude.
- Object storage/S3 tương thích.
- Quét virus tự động.
- OCR đọc giấy phép kinh doanh.
- Quy trình yêu cầu bổ sung hồ sơ thay vì từ chối ngay.

