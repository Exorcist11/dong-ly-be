# Đặc Tả API: Authentication, RBAC & User Management (API Specification)

Tài liệu này quy định chi tiết hợp đồng giao tiếp RESTful API của Module **Authentication, RBAC & User Management (BE-001)**.

---

## 1. Chuẩn Phản Hồi Chung (Standard Envelope)

Mọi phản hồi thành công tuân thủ mẫu:
```json
{
  "success": true,
  "message": "Thông điệp xử lý",
  "data": { ... },
  "timestamp": "2026-10-09T00:00:00Z"
}
```

Mọi phản hồi lỗi tuân thủ mẫu:
```json
{
  "status": 401,
  "code": "UNAUTHORIZED",
  "message": "Tên đăng nhập hoặc mật khẩu không chính xác",
  "path": "/api/v1/auth/login",
  "timestamp": "2026-10-09T00:00:00Z"
}
```

Phản hồi phân trang tuân thủ mẫu:
```json
{
  "success": true,
  "message": "Lấy danh sách thành công",
  "data": [ ... ],
  "pagination": {
    "page": 0,
    "size": 20,
    "totalElements": 4,
    "totalPages": 1,
    "first": true,
    "last": true
  },
  "timestamp": "2026-10-09T00:00:00Z"
}
```

---

## 2. Nhóm Endpoint Xác Thực (`/api/v1/auth`)

| Method | Endpoint | Quyền hạn yêu cầu | Mô tả |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/auth/login` | **PUBLIC** | Xác thực tài khoản và cấp phát bộ token (Access & Refresh Token). |
| `GET` | `/api/v1/auth/me` | **AUTHENTICATED** | Lấy thông tin tài khoản hiện tại kèm roles và permissions. |
| `POST` | `/api/v1/auth/refresh` | **PUBLIC** | Xoay vòng Refresh Token (Token Rotation) để lấy token mới. |
| `POST` | `/api/v1/auth/logout` | **AUTHENTICATED** | Đăng xuất phiên làm việc và thu hồi Refresh Token hiện tại. |
| `POST` | `/api/v1/auth/change-password` | **AUTHENTICATED** | Đổi mật khẩu (`currentPassword`, `newPassword` 8–64 ký tự). Sai mật khẩu hiện tại trả `422`. Thành công thì thu hồi toàn bộ Refresh Token, phải đăng nhập lại. |

---

## 3. Nhóm Endpoint Quản Lý Danh Mục Quyền Hạn (`/api/v1/permissions`)

### 3.1. Lấy danh mục quyền hạn hệ thống (Permission Catalog)
* **Endpoint**: `GET /api/v1/permissions`
* **Quyền hạn**: `hasAuthority('PERMISSION_READ') or hasAuthority('ROLE_READ')`
* **Query Parameters**:
  * `module` (tùy chọn): Lọc theo module (`USER`, `ROLE`, `ROUTE`, `FLEET`,...).
* **Response Body (200 OK)**:
```json
{
  "success": true,
  "message": "Lấy danh mục quyền hạn thành công",
  "data": {
    "total": 19,
    "modules": [
      {
        "module": "USER",
        "moduleName": "Quản lý người dùng",
        "permissions": [
          {
            "id": "e5b8...-...",
            "code": "USER_READ",
            "name": "Xem người dùng",
            "description": "Quyền tra cứu danh sách và xem chi tiết người dùng",
            "module": "USER",
            "action": "READ"
          }
        ]
      }
    ]
  },
  "timestamp": "2026-10-10T00:00:00Z"
}
```

---

## 4. Nhóm Endpoint Quản Trị Vai Trò & Phân Quyền (`/api/v1/roles`)

### 4.1. Lấy danh sách vai trò phân trang & tìm kiếm
* **Endpoint**: `GET /api/v1/roles`
* **Quyền hạn**: `hasAuthority('ROLE_READ')`
* **Query Parameters**: `page` (default 0), `size` (default 20, max 100), `sort` (default `createdAt,desc`), `search` (tìm theo code hoặc name), `status` (`ACTIVE`, `INACTIVE`).
* **Response Body (200 OK)**: Trả về danh sách theo chuẩn `PageResponse<RoleResponse>`.

### 4.2. Lấy chi tiết vai trò kèm toàn bộ quyền hạn
* **Endpoint**: `GET /api/v1/roles/{id}`
* **Quyền hạn**: `hasAuthority('ROLE_READ')`
* **Response Body (200 OK)**: Trả về `RoleDetailResponse` gồm thông tin vai trò và mảng `permissions`.

### 4.3. Tạo mới vai trò tùy chỉnh
* **Endpoint**: `POST /api/v1/roles`
* **Quyền hạn**: `hasAuthority('ROLE_CREATE')`
* **Request Body**:
```json
{
  "code": "DISPATCHER",
  "name": "Điều hành bến bãi",
  "description": "Nhân viên điều phối xe tại bến",
  "permissionCodes": ["TRIP_READ", "TRIP_MANAGE"]
}
```
* **Response Body (201 Created)**: Trả về `RoleDetailResponse`.

### 4.4. Cập nhật tên và mô tả vai trò
* **Endpoint**: `PUT /api/v1/roles/{id}`
* **Quyền hạn**: `hasAuthority('ROLE_UPDATE')`
* **Ràng buộc**: Chặn chỉnh sửa vai trò hệ thống (`is_system = true` hoặc `ADMIN`) với mã lỗi 403 `SYSTEM_ROLE_PROTECTED`.
* **Request Body**:
```json
{
  "name": "Điều hành bến xe trung tâm",
  "description": "Cập nhật mô tả điều hành xe"
}
```

### 4.5. Cập nhật trạng thái vai trò
* **Endpoint**: `PATCH /api/v1/roles/{id}/status`
* **Quyền hạn**: `hasAuthority('ROLE_UPDATE')`
* **Ràng buộc**:
  * Không cho phép vô hiệu hóa vai trò hệ thống (`SYSTEM_ROLE_PROTECTED`).
  * Không cho phép vô hiệu hóa vai trò đang được gán cho người dùng (409 `ROLE_IN_USE`).
* **Request Body**:
```json
{
  "status": "INACTIVE"
}
```

### 4.6. Xem danh sách quyền của vai trò
* **Endpoint**: `GET /api/v1/roles/{id}/permissions`
* **Quyền hạn**: `hasAuthority('ROLE_READ')`
* **Response Body (200 OK)**: Mảng danh sách `List<PermissionResponse>`.

### 4.7. Gán toàn bộ danh mục quyền cho vai trò
* **Endpoint**: `PUT /api/v1/roles/{id}/permissions`
* **Quyền hạn**: `hasAuthority('ROLE_ASSIGN')`
* **Ràng buộc**:
  * Thực thi trong một `@Transactional` duy nhất.
  * Toàn bộ mã quyền phải tồn tại trong database (nếu có mã không tồn tại, trả về 404 `RESOURCE_NOT_FOUND` và rollback hoàn toàn).
* **Request Body**:
```json
{
  "permissionCodes": ["ROUTE_READ", "TRIP_READ"]
}
```

### 4.8. Xóa vai trò tùy chỉnh
* **Endpoint**: `DELETE /api/v1/roles/{id}`
* **Quyền hạn**: `hasAuthority('ROLE_DELETE')`
* **Ràng buộc**:
  * Không được xóa vai trò hệ thống (403 `SYSTEM_ROLE_PROTECTED`).
  * Không được xóa vai trò đang được gán cho người dùng (409 `ROLE_IN_USE`).

---

## 5. Nhóm Endpoint Quản Lý Người Dùng & Vai Trò Người Dùng (`/api/v1/users`)

| Method | Endpoint | Quyền hạn yêu cầu | Mô tả |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/users` | `hasAuthority('USER_READ')` | Lấy danh sách người dùng phân trang |
| `GET` | `/api/v1/users/{id}` | `isAuthenticated()` | Lấy chi tiết người dùng (Yêu cầu `USER_READ` hoặc chính chủ - Chống IDOR) |
| `POST` | `/api/v1/users` | `hasAuthority('USER_CREATE')` | Tạo người dùng mới và gán danh sách `roleCodes` ban đầu. Chặn gán `ADMIN` nếu người gọi không phải `ADMIN`. |
| `PUT` | `/api/v1/users/{id}` | `hasAuthority('USER_UPDATE')` | Cập nhật hồ sơ và `roleCodes`. Chặn non-admin sửa profile của `ADMIN` hoặc gán role `ADMIN`. |
| `PATCH` | `/api/v1/users/{id}/status` | `hasAuthority('USER_UPDATE')` | Cập nhật trạng thái (`ACTIVE`, `INACTIVE`, `LOCKED`). Chặn khóa tài khoản `ADMIN` bởi non-admin và chặn khóa `ADMIN` cuối cùng. Thu hồi toàn bộ refresh token khi bị khóa. |
| `GET` | `/api/v1/users/{id}/roles` | `isAuthenticated()` | Lấy danh sách các vai trò của người dùng (Yêu cầu `USER_READ`, `ROLE_READ` hoặc chính chủ). |
| `PUT` | `/api/v1/users/{id}/roles` | `hasAuthority('ROLE_ASSIGN') or hasRole('ADMIN')` | Cập nhật danh sách vai trò của người dùng trong một transaction. Chặn tự nâng quyền, validate role `ACTIVE` và tự động thu hồi refresh token của user. |

### 5.1. Cập nhật danh sách vai trò của người dùng (`PUT /api/v1/users/{id}/roles`)
* **Request Body**:
```json
{
  "roleCodes": ["OPERATOR", "STAFF"]
}
```
* **Response Body (200 OK)**:
```json
{
  "success": true,
  "message": "Cập nhật danh sách vai trò của người dùng thành công",
  "data": [
    {
      "id": "c1c11111-1111-1111-1111-111111111111",
      "code": "OPERATOR",
      "name": "Nhân viên điều hành",
      "description": "Quản lý lịch trình và phân bổ chuyến xe",
      "status": "ACTIVE",
      "isSystem": true,
      "createdAt": "2026-10-09T00:00:00Z"
    }
  ],
  "timestamp": "2026-10-10T00:00:00Z"
}
```

---

## 6. Nhóm Endpoint CRM Booking (`/api/v1/crm/bookings`)

| Method | Endpoint | Quyền hạn yêu cầu | Mô tả |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/crm/bookings/trips/search` | `hasAuthority('BOOKING_READ')` | Tìm kiếm chuyến xe mở bán theo ngày, tuyến đường, địa phương xuất phát/đích và từ khóa. Trả về thông tin chuyến, phương tiện, giá vé, số ghế khả dụng. |
| `GET` | `/api/v1/crm/bookings/trips/{tripId}/seat-map` | `hasAuthority('BOOKING_READ')` | Lấy sơ đồ lưới ghế (tầng, hàng, cột), danh sách điểm đón/trả và trạng thái chiếm chỗ thời gian thực từng ghế (`AVAILABLE`, `HELD`, `BOOKED`, `LOCKED`). |
| `POST` | `/api/v1/crm/bookings/hold` | `hasAuthority('BOOKING_MANAGE')` | Giữ một hoặc nhiều ghế tạm thời (mặc định 10 phút). Chống race condition với Pessimistic Lock & DB Partial Unique Constraint. |
| `POST` | `/api/v1/crm/bookings/{id}/confirm` | `hasAuthority('BOOKING_MANAGE')` | Xác nhận booking giữ ghế thành công: kiểm tra thời hạn, quyền sở hữu, tính lại giá vé, ghi nhận thanh toán (`CASH`, `BANK_TRANSFER`, `VIETQR`) và phát hành vé điện tử. |
| `POST` | `/api/v1/crm/bookings/{id}/cancel-hold` | `hasAuthority('BOOKING_MANAGE')` | Hủy giữ ghế chủ động trước khi hết hạn bởi nhân viên sở hữu booking hoặc Quản trị viên. |
| `GET` | `/api/v1/crm/bookings/trips/{tripId}/manifest` | `hasAuthority('BOOKING_READ')` | Danh sách hành khách đã xác nhận của chuyến, xếp theo thứ tự điểm đón. |
| `PATCH` | `/api/v1/crm/bookings/{id}/items/{itemId}/seat` | `hasAuthority('BOOKING_MANAGE')` | Đổi ghế cho một hành khách trên cùng chuyến (`newSeatId`). |

### 6.1. Tìm kiếm chuyến xe mở bán (`GET /api/v1/crm/bookings/trips/search`)
* **Query Parameters**:
  * `departureDate` (bắt buộc, định dạng `YYYY-MM-DD`, ví dụ: `2026-10-15`)
  * `routeId` (tùy chọn, UUID)
  * `originLocationId` (tùy chọn, UUID)
  * `destinationLocationId` (tùy chọn, UUID)
  * `keyword` (tùy chọn, chuỗi tìm kiếm mã chuyến, biển số xe, tên tuyến)
  * `page` (tùy chọn, mặc định 0)
  * `size` (tùy chọn, mặc định 20, tối đa 100)
  * `sort` (tùy chọn, mặc định `departureTime,asc`)
* **Response Body (200 OK)**: Chuẩn `PageResponse<CrmTripSearchResultResponse>`.

### 6.2. Lấy sơ đồ ghế chuyến xe thời gian thực (`GET /api/v1/crm/bookings/trips/{tripId}/seat-map`)
* **Path Variable**: `tripId` (UUID chuyến xe)
* **Response Body (200 OK)**: Chuẩn `ApiResponse<CrmTripSeatMapResponse>`.
  * Bao gồm ma trận kích thước xe (`totalFloors`, `totalRows`, `totalColumns`).
  * Chi tiết danh sách ghế với cờ `isBookable`, `calculatedPrice` (`basePrice + seatExtraPrice`) và `occupancyStatus`.
  * Danh sách các điểm dừng đón/trả trên tuyến kèm phụ phí.

### 6.3. Giữ ghế tạm thời (`POST /api/v1/crm/bookings/hold`)
* **Quyền hạn**: `hasAuthority('BOOKING_MANAGE')`
* **Request Body**:
```json
{
  "tripId": "d04a6011-8fcb-48c0-bc66-3d758f8e025f",
  "seatIds": ["7a51833c-3dae-4cf4-a957-c584cb0255a4", "b3ec2e0d-13b7-4a6f-bd1a-b67ae2d1920c"],
  "pickupStopId": "38b934b0-a548-4cb9-99fc-767a57a58a9e",
  "dropoffStopId": "3f422e57-a9a3-4a1d-9e66-e04f05ba67bb",
  "note": "Khách gọi hotline giữ chỗ"
}
```
* **Response Body (201 Created)**:
```json
{
  "success": true,
  "message": "Giữ ghế thành công trong 10 phút",
  "data": {
    "bookingId": "c9287c80-e713-4074-b5a8-4c80cb5f7aa1",
    "bookingCode": "DL-261011-ABCD",
    "tripId": "d04a6011-8fcb-48c0-bc66-3d758f8e025f",
    "tripCode": "TRP-HN-TH-01",
    "status": "HOLDING",
    "expiresAt": "2026-10-11T10:25:00Z",
    "remainingSeconds": 600,
    "heldSeats": [
      {
        "seatId": "7a51833c-3dae-4cf4-a957-c584cb0255a4",
        "seatNumber": "A01",
        "floor": 1,
        "price": 200000.00
      }
    ],
    "estimatedTotalPrice": 200000.00
  },
  "timestamp": "2026-10-11T10:15:00Z"
}
```
* **Lỗi có thể trả về**:
  * `409 Conflict` (`SEAT_ALREADY_RESERVED`): Một hoặc nhiều ghế đã có người giữ hoặc đặt thành công.
  * `400 Bad Request` (`SEAT_NOT_AVAILABLE`): Ghế không thuộc chuyến xe hoặc bị khóa hỏng.

### 6.4. Xác nhận booking và phát hành vé (`POST /api/v1/crm/bookings/{id}/confirm`)
* **Path Variable**: `id` (UUID của Booking đang ở trạng thái `HOLDING`)
* **Quyền hạn**: `hasAuthority('BOOKING_MANAGE')`
* **Ràng buộc**: Phải được xác nhận bởi chính nhân viên đã giữ chỗ (hoặc người có quyền Admin); Phải còn hạn giữ ghế; Tiền thanh toán `amount` phải khớp chính xác với `totalPrice` được tính lại ở Backend.
* **Request Body**:
```json
{
  "customerName": "Nguyễn Văn A",
  "customerPhone": "0987654321",
  "customerEmail": "nguyenvana@gmail.com",
  "pickupStopId": "38b934b0-a548-4cb9-99fc-767a57a58a9e",
  "dropoffStopId": "3f422e57-a9a3-4a1d-9e66-e04f05ba67bb",
  "passengers": [
    {
      "seatId": "7a51833c-3dae-4cf4-a957-c584cb0255a4",
      "passengerName": "Nguyễn Văn A",
      "passengerPhone": "0987654321"
    }
  ],
  "payment": {
    "method": "CASH",
    "amount": 200000.00,
    "referenceCode": null,
    "note": "Khách thanh toán tiền mặt tại quầy"
  },
  "note": "Đã thu đủ tiền"
}
```
* **Response Body (200 OK)**: Chuẩn `ApiResponse<BookingResponse>`.
  * Trả về thông tin chi tiết Booking, Customer, danh sách Ticket phát hành (`ticketCode`, `qrCode`, `seatNumber`), và Payment.
* **Lỗi có thể trả về**:
  * `410 Gone` (`SEAT_HOLD_EXPIRED`): Đã hết thời hạn giữ ghế, ghế đã được tự động giải phóng.
  * `403 Forbidden` (`FORBIDDEN`): Nhân viên khác cố gắng xác nhận booking không phải do mình giữ.
  * `400 Bad Request` (`INVALID_PAYMENT_AMOUNT`): Số tiền gửi lên không khớp với giá vé backend tính toán.
  * `409 Conflict` (`BOOKING_ALREADY_CONFIRMED`): Booking đã được thanh toán và xác nhận trước đó (Idempotency).

### 6.5. Hủy giữ ghế chủ động (`POST /api/v1/crm/bookings/{id}/cancel-hold`)
* **Path Variable**: `id` (UUID của Booking đang ở trạng thái `HOLDING`)
* **Quyền hạn**: `hasAuthority('BOOKING_MANAGE')`
* **Response Body (200 OK)**: Chuẩn `ApiResponse<Void>` thông báo giải phóng ghế thành công.
* **Lỗi có thể trả về**:
  * `403 Forbidden` (`FORBIDDEN`): Không có quyền hủy booking của người khác.
  * `400 Bad Request` (`INVALID_STATUS_TRANSITION`): Booking không ở trạng thái `HOLDING`.

### 6.6. Đổi ghế (`PATCH /api/v1/crm/bookings/{id}/items/{itemId}/seat`)
* **Request Body**: `{ "newSeatId": "<UUID ghế mới>" }`. Trả về `BookingResponse` đã cập nhật.
* Đơn `HELD` còn hạn: đổi được sang ghế khác giá, tổng tiền tính lại.
* Đơn `CONFIRMED`: chỉ đổi sang ghế cùng giá; mã vé giữ nguyên, mã QR được ký lại.
* **Lỗi có thể trả về**: `409` (`SEAT_ALREADY_RESERVED`) ghế đã có người giữ/đặt; `422` chuyến đã xuất bến, khác giá hoặc vé đã check-in; lỗi `SEAT_HOLD_EXPIRED` khi hết hạn giữ chỗ.

### 6.7. Soát vé lên xe (`POST /api/v1/crm/tickets/check-in`)
* **Quyền hạn**: `hasAuthority('TICKET_CHECK_IN')`
* **Request Body**: `{ "tripId": "<UUID>", "qrCode": "<nội dung QR>" }` khi quét, hoặc `{ "tripId": "<UUID>", "ticketCode": "TK-..." }` khi nhân viên tự chọn khách. Mã quét từ camera phải gửi ở `qrCode` vì chỉ trường này được kiểm tra chữ ký.
* **Response `result`**: `ACCEPTED`, `ALREADY_CHECKED_IN`, `WRONG_TRIP`, `CANCELLED`, kèm thông tin vé.
* **Lỗi có thể trả về**: `400` QR không hợp lệ hoặc hết hạn; `404` không có vé; `422` chuyến đã hủy, đã kết thúc hoặc còn hơn 12 tiếng mới chạy.
* **Hoàn tác**: `POST /api/v1/crm/tickets/{ticketCode}/undo-check-in`. Đơn có vé đã soát thì không hủy được cho tới khi hoàn tác.

---

## 7. Số Liệu Tổng Quan (`/api/v1/dashboard`)

| Method | Endpoint | Quyền yêu cầu | Mô tả |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/dashboard/summary?range=` | `hasAuthority('BOOKING_READ')` | `range`: `TODAY` (mặc định), `LAST_7_DAYS`, `LAST_30_DAYS`. |

* Mỗi chỉ số (`ticketsSold`, `revenue`, `trips`, `newCustomers`) gồm `current` và `previous` (kỳ liền trước cùng độ dài).
* `revenue` là `null` khi người gọi không có quyền `PAYMENT_READ`.
* `daily` luôn có tối thiểu 7 ngày để vẽ biểu đồ.

---

### 7.1. Báo cáo doanh thu (`/api/v1/reports/revenue`)

| Method | Endpoint | Quyền yêu cầu | Mô tả |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/reports/revenue?from=&to=` | `hasAuthority('PAYMENT_READ')` | Tổng hợp theo ngày, tuyến, hình thức, kênh, nhân viên. |
| `GET` | `/api/v1/reports/revenue/export?from=&to=` | `hasAuthority('PAYMENT_READ')` | File Excel kèm danh sách giao dịch. |

* `from`, `to` dạng `YYYY-MM-DD`, tính cả hai đầu, theo giờ Việt Nam, tối đa 366 ngày.
* Tiền thu tính theo ngày thu, tiền hoàn trừ vào ngày hoàn. Dashboard dùng cùng cách tính.

### 7.1b. Chi phí và lãi lỗ chuyến

| Method | Endpoint | Quyền yêu cầu | Mô tả |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/trips/{id}/expenses` | `hasAuthority('TRIP_EXPENSE_READ')` | Bảng chi phí, kèm chi phí chuyến cùng tuyến gần nhất để điền nhanh. |
| `PUT` | `/api/v1/trips/{id}/expenses` | `hasAuthority('TRIP_EXPENSE_MANAGE')` | Lưu cả bảng. Loại không gửi lên thì bị xóa. |
| `GET` | `/api/v1/reports/trip-profit?from=&to=` | `hasAuthority('TRIP_EXPENSE_READ')` | Lãi lỗ theo chuyến, tuyến, xe và loại chi phí. |
| `GET` | `/api/v1/reports/trip-profit/export?from=&to=` | `hasAuthority('TRIP_EXPENSE_READ')` | File Excel. |

* Doanh thu và lãi là `null` (Excel không có cột) khi người gọi thiếu quyền `PAYMENT_READ`.
* Báo cáo tính theo **ngày xe chạy**, khác báo cáo doanh thu (tính theo ngày thu tiền), nên hai con số có thể lệch nhau.
* `PUT` phải gửi lại `revision` đã nhận khi mở bảng; nếu người khác vừa sửa thì trả `409`.
* `tripsMissingExpenses`: số chuyến đã chạy chưa nhập chi phí, khi đó lãi đang cao hơn thực tế.

### 7.2. Thông báo khách đặt trên web (`/api/v1/crm/online-bookings`)

| Method | Endpoint | Quyền yêu cầu | Mô tả |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/crm/online-bookings` | `hasAuthority('BOOKING_READ')` | Tối đa 20 đơn trong 24 giờ qua. |
| `GET` | `/api/v1/crm/online-bookings/stream` | `hasAuthority('BOOKING_READ')` | Kênh SSE. Sự kiện `booking` báo có đơn mới và không kèm dữ liệu; client gọi API trên để đọc. |

---

### 7.3. Tin tức (`/api/v1/articles`)

Mọi endpoint yêu cầu `hasAuthority('ARTICLE_MANAGE')`.

| Method | Endpoint | Mô tả |
| :--- | :--- | :--- |
| `GET` | `/api/v1/articles?keyword=&category=&status=&page=&size=` | Danh sách, không kèm `content`. |
| `GET` | `/api/v1/articles/{id}` | Mở bài để sửa. |
| `POST` | `/api/v1/articles` | Tạo bài. `status` là `DRAFT` hoặc `PUBLISHED`. |
| `PUT` | `/api/v1/articles/{id}` | Sửa, đăng, gỡ. Phải gửi lại `version`; người khác vừa sửa thì trả `409`. |
| `DELETE` | `/api/v1/articles/{id}` | Xóa hẳn. |
| `POST` | `/api/v1/articles/images` | Tải ảnh (`multipart`, trường `file`), JPG/PNG/WebP, tối đa 3 MB. Trả mã ảnh. |

* `category`: `NEWS`, `POLICY`, `PROMOTION`, `NOTICE`. Đăng bài cần đủ mô tả ngắn và nội dung.
* `content` là Markdown. Ảnh đã tải viết `![mô tả](/article-images/{id})`; giao diện tự ghép địa chỉ API phía trước.
* `slug` lấy từ tiêu đề và cố định từ lần đăng đầu tiên.

---

## 8. Quyền Trên Nhóm Thanh Toán Trực Tuyến (`/api/v1/payments`)

* Khởi tạo thanh toán: `PAYMENT_MANAGE` hoặc `BOOKING_MANAGE`.
* Xem trạng thái / tra theo mã giao dịch: `PAYMENT_READ` hoặc `BOOKING_READ`.
* Cổng bị tắt trong cấu hình sẽ bị từ chối. Ở môi trường `prod`, cổng `MOCK` tắt mặc định và `VNPAY` chỉ bật khi có đủ `VNPAY_TMN_CODE` và `VNPAY_HASH_SECRET`.

---

## 9. API Công Khai Cho Trang Đặt Vé (`/api/v1/public`)

Dùng cho ứng dụng `dong-ly-web`, không cần đăng nhập. Không trả ID nội bộ của đơn, hồ sơ khách hàng, biển số xe trước khi thanh toán hay lý do ghế bị chiếm.

| Method | Endpoint | Mô tả |
| :--- | :--- | :--- |
| `GET` | `/public/routes` | Các cặp điểm đi - điểm đến đang khai thác. |
| `POST` | `/public/trips/search` | Chuyến đang mở bán, chưa khởi hành trong ngày. Body: `originLocationId`, `destinationLocationId`, `departureDate`. |
| `GET` | `/public/trips/{tripId}/seat-map` | Sơ đồ ghế (`available`), giá từng ghế, điểm đón/trả, `maxSeatsPerBooking`, `holdMinutes`. |
| `POST` | `/public/bookings/hold` | Giữ ghế: `tripId`, `customerName`, `customerPhone`, `passengers[{seatId, passengerName}]`, `pickupStopId`, `dropoffStopId`, `note`. Đơn có kênh `ONLINE`, giữ 30 phút (`PUBLIC_API_HOLD_MINUTES`) nhưng không quá giờ khởi hành. |
| `POST` | `/public/bookings/lookup` | Xem đơn bằng `bookingCode` + `phone`. Sai mã hay sai số đều trả `404` giống nhau. |
| `POST` | `/public/bookings/cancel-hold` | Khách hủy đơn `ONLINE` đang giữ chỗ bằng `bookingCode` + `phone`. |
| `GET` | `/public/articles?category=&page=&size=` | Bài đã đăng, mới nhất trước, không kèm nội dung. |
| `GET` | `/public/articles/{slug}` | Nội dung một bài. Bản nháp trả `404`. |
| `GET` | `/public/article-images/{id}` | Ảnh trong bài. |

* Đơn chỉ thành vé khi nhân viên ghi nhận thanh toán (`/api/v1/payments/counter/*` hoặc xác nhận CRM). Đơn `ONLINE` không thuộc riêng nhân viên nào nên ai có quyền đều xác nhận được.
* Giới hạn theo IP, vượt mức trả `429` (`RATE_LIMITED`): 10 lượt giữ ghế và 30 lượt tra cứu/hủy mỗi 10 phút, 120 lượt xem mỗi phút (tin tức và ảnh đếm riêng, 600 lượt). Mỗi đơn tối đa 5 ghế, mỗi số điện thoại tối đa 2 đơn đang giữ. Chỉnh bằng các biến `PUBLIC_API_*`.
* `POST /api/v1/auth/login` trả `429` sau 20 lần sai từ một IP trong 10 phút (`LOGIN_FAILURES_PER_WINDOW`).
* Bộ đếm nằm trong bộ nhớ tiến trình: chạy nhiều instance cần chuyển sang kho dùng chung.
