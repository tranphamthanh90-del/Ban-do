package com.example.data

import com.example.model.AlertPoint
import com.example.model.AlertSource
import com.example.model.AlertType
import com.example.model.ApplicableVehicles
import com.example.model.GeoCoordinate

object AlertPointsRepository {

    val defaultCenter = GeoCoordinate(lat = 10.8015, lng = 106.6524)

    val speedLimitOptions: List<Int> = listOf(30, 40, 50, 60, 70, 80, 90, 100, 120)

    val overspeedToleranceOptions: List<Int> = listOf(0, 3, 5)

    val points: List<AlertPoint> = listOf(
        // === Đường Cộng Hòa & khu vực Sân bay Tân Sơn Nhất ===
        AlertPoint(
            id = "cam_01",
            name = "Camera phạt nguội Ngã tư Cộng Hòa - Út Tịch",
            roadName = "Đường Cộng Hòa, Q. Tân Bình",
            lat = 10.8015,
            lng = 106.6524,
            type = AlertType.SPEED_CAMERA,
            speedLimitKmh = 50,
            speedLimitCar = 50,
            speedLimitMoto = 50,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 350f
        ),
        AlertPoint(
            id = "light_01",
            name = "Đèn đỏ Ngã tư Cộng Hòa - Hoàng Hoa Thám",
            roadName = "Đường Cộng Hòa, Q. Tân Bình",
            lat = 10.8031,
            lng = 106.6476,
            type = AlertType.RED_LIGHT_CAMERA,
            speedLimitKmh = 50,
            speedLimitCar = 50,
            speedLimitMoto = 50,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 300f
        ),
        AlertPoint(
            id = "speed_01",
            name = "Khu đông dân cư Cộng Hòa (Ô tô 60 / Xe máy 50)",
            roadName = "Cộng Hòa - Hoàng Hoa Thám",
            lat = 10.8060,
            lng = 106.6580,
            type = AlertType.SPEED_ZONE,
            speedLimitKmh = 50,
            speedLimitCar = 60,
            speedLimitMoto = 50,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 250f
        ),
        AlertPoint(
            id = "nostop_01",
            name = "Camera cấm dừng đỗ ô tô cổng Sân bay Tân Sơn Nhất",
            roadName = "Đường Trường Sơn, Q. Tân Bình",
            lat = 10.8132,
            lng = 106.6635,
            type = AlertType.NO_STOP_CAMERA,
            speedLimitKmh = 40,
            speedLimitCar = 40,
            speedLimitMoto = 40,
            applicableVehicles = ApplicableVehicles.CAR,
            alertRadiusMeters = 220f
        ),
        AlertPoint(
            id = "cong_01",
            name = "Điểm hay ùn tắc Vòng xoay Lăng Cha Cả",
            roadName = "Hoàng Văn Thụ, Q. Tân Bình",
            lat = 10.8007,
            lng = 106.6626,
            type = AlertType.CONGESTION_FLOOD,
            speedLimitKmh = 40,
            speedLimitCar = 40,
            speedLimitMoto = 40,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 260f
        ),

        // === Đường Trường Chinh ===
        AlertPoint(
            id = "lane_01",
            name = "Camera phạt nguội lấn làn xe máy Trường Chinh",
            roadName = "Đường Trường Chinh, Q. Tân Bình",
            lat = 10.8058,
            lng = 106.6392,
            type = AlertType.LANE_CAMERA,
            speedLimitKmh = 50,
            speedLimitCar = 60,
            speedLimitMoto = 50,
            applicableVehicles = ApplicableVehicles.MOTO,
            alertRadiusMeters = 320f
        ),
        AlertPoint(
            id = "noturn_01",
            name = "Cấm ô tô rẽ trái Ngã tư Bảy Hiền",
            roadName = "Trường Chinh - Cách Mạng Tháng 8",
            lat = 10.7931,
            lng = 106.6528,
            type = AlertType.NO_LEFT_TURN,
            speedLimitKmh = 50,
            speedLimitCar = 50,
            speedLimitMoto = 50,
            applicableVehicles = ApplicableVehicles.CAR,
            alertRadiusMeters = 220f
        ),
        AlertPoint(
            id = "nostop_02",
            name = "Cấm dừng đỗ cổng Bệnh viện Thống Nhất",
            roadName = "Lý Thường Kiệt, Q. Tân Bình",
            lat = 10.7916,
            lng = 106.6531,
            type = AlertType.NO_STOPPING,
            speedLimitKmh = 40,
            speedLimitCar = 40,
            speedLimitMoto = 40,
            applicableVehicles = ApplicableVehicles.CAR,
            alertRadiusMeters = 200f
        ),

        // === Đại lộ Phạm Văn Đồng (làn ô tô 70-80 km/h, làn xe máy 50-60 km/h) ===
        AlertPoint(
            id = "cam_pvd_01",
            name = "Camera tốc độ Phạm Văn Đồng (Ô tô 70 / Xe máy 50)",
            roadName = "Phạm Văn Đồng, Q. Gò Vấp",
            lat = 10.8225,
            lng = 106.6948,
            type = AlertType.SPEED_CAMERA,
            speedLimitKmh = 60,
            speedLimitCar = 70,
            speedLimitMoto = 50,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 400f
        ),
        AlertPoint(
            id = "res_pvd_01",
            name = "Vào khu đông dân cư Phạm Văn Đồng - Bình Lợi",
            roadName = "Phạm Văn Đồng, Q. Bình Thạnh",
            lat = 10.8246,
            lng = 106.7105,
            type = AlertType.RESIDENTIAL_ENTER,
            speedLimitKmh = 60,
            speedLimitCar = 60,
            speedLimitMoto = 50,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 300f
        ),
        AlertPoint(
            id = "radar_pvd_01",
            name = "Bắn tốc độ lưu động cầu Bình Lợi (Ô tô 80 / Xe máy 60)",
            roadName = "Phạm Văn Đồng, TP. Thủ Đức",
            lat = 10.8312,
            lng = 106.7230,
            type = AlertType.MOBILE_RADAR,
            speedLimitKmh = 60,
            speedLimitCar = 80,
            speedLimitMoto = 60,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 400f
        ),

        // === Điện Biên Phủ & Xa lộ Hà Nội ===
        AlertPoint(
            id = "cam_03",
            name = "Camera vượt đèn đỏ Ngã tư Hàng Xanh",
            roadName = "Điện Biên Phủ, Q. Bình Thạnh",
            lat = 10.8012,
            lng = 106.7113,
            type = AlertType.RED_LIGHT_CAMERA,
            speedLimitKmh = 50,
            speedLimitCar = 50,
            speedLimitMoto = 50,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 350f
        ),
        AlertPoint(
            id = "nomoto_hx_01",
            name = "Cầu vượt thép Hàng Xanh — Cấm xe máy giờ cao điểm",
            roadName = "Điện Biên Phủ, Q. Bình Thạnh",
            lat = 10.8016,
            lng = 106.7124,
            type = AlertType.NO_VEHICLE_BY_HOUR,
            speedLimitKmh = 50,
            speedLimitCar = 60,
            speedLimitMoto = 50,
            applicableVehicles = ApplicableVehicles.MOTO,
            alertRadiusMeters = 280f
        ),
        AlertPoint(
            id = "bot_xlhn_01",
            name = "Trạm thu phí BOT Xa lộ Hà Nội (chỉ Ô tô)",
            roadName = "Xa lộ Hà Nội, TP. Thủ Đức",
            lat = 10.8364,
            lng = 106.7621,
            type = AlertType.TOLL_BOT,
            speedLimitKmh = 40,
            speedLimitCar = 40,
            speedLimitMoto = 40,
            applicableVehicles = ApplicableVehicles.CAR,
            alertRadiusMeters = 450f
        ),
        AlertPoint(
            id = "speed_xlhn_01",
            name = "Xa lộ Hà Nội (Làn ô tô 80 / Làn xe máy 60 km/h)",
            roadName = "Xa lộ Hà Nội, TP. Thủ Đức",
            lat = 10.8180,
            lng = 106.7574,
            type = AlertType.SPEED_ZONE,
            speedLimitKmh = 80,
            speedLimitCar = 80,
            speedLimitMoto = 60,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 450f
        ),
        AlertPoint(
            id = "end_xlhn_01",
            name = "Hết hạn chế tốc độ hướng Suối Tiên",
            roadName = "Xa lộ Hà Nội, TP. Thủ Đức",
            lat = 10.8588,
            lng = 106.7885,
            type = AlertType.END_RESTRICTIONS,
            speedLimitKmh = 80,
            speedLimitCar = 90,
            speedLimitMoto = 70,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 300f
        ),

        // === Đại lộ Võ Văn Kiệt & Hầm Thủ Thiêm & Mai Chí Thọ ===
        AlertPoint(
            id = "speed_vvk_01",
            name = "Đại lộ Võ Văn Kiệt (Ô tô 60 / Xe máy 50 km/h)",
            roadName = "Võ Văn Kiệt, Q.1 - Q.5",
            lat = 10.7589,
            lng = 106.6879,
            type = AlertType.SPEED_ZONE,
            speedLimitKmh = 60,
            speedLimitCar = 60,
            speedLimitMoto = 50,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 350f
        ),
        AlertPoint(
            id = "tunnel_01",
            name = "Hầm sông Sài Gòn (Ô tô 60 / Xe máy 40 km/h)",
            roadName = "Võ Văn Kiệt - Mai Chí Thọ",
            lat = 10.7689,
            lng = 106.7095,
            type = AlertType.TUNNEL_OVERPASS,
            speedLimitKmh = 60,
            speedLimitCar = 60,
            speedLimitMoto = 40,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 380f
        ),
        AlertPoint(
            id = "cam_04",
            name = "Camera tốc độ Mai Chí Thọ (Ô tô 70 / Xe máy 50 km/h)",
            roadName = "Mai Chí Thọ, TP. Thủ Đức",
            lat = 10.7825,
            lng = 106.7368,
            type = AlertType.SPEED_CAMERA,
            speedLimitKmh = 60,
            speedLimitCar = 70,
            speedLimitMoto = 50,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 400f
        ),
        AlertPoint(
            id = "nomoto_ct_01",
            name = "Nút giao An Phú — Cao tốc cấm xe máy",
            roadName = "Cao tốc TP.HCM - Long Thành, Thủ Đức",
            lat = 10.7972,
            lng = 106.7524,
            type = AlertType.NO_ENTRY,
            speedLimitKmh = 60,
            speedLimitCar = 80,
            speedLimitMoto = 50,
            applicableVehicles = ApplicableVehicles.MOTO,
            alertRadiusMeters = 380f
        ),

        // === Trung tâm Quận 1, Quận 3 & Nguyễn Văn Linh ===
        AlertPoint(
            id = "cam_05",
            name = "Camera phạt nguội Nam Kỳ Khởi Nghĩa",
            roadName = "Nam Kỳ Khởi Nghĩa, Q.3",
            lat = 10.7918,
            lng = 106.6808,
            type = AlertType.SPEED_CAMERA,
            speedLimitKmh = 50,
            speedLimitCar = 50,
            speedLimitMoto = 50,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 300f
        ),
        AlertPoint(
            id = "nopark_q1_01",
            name = "Cấm đỗ ô tô con tuyến Đồng Khởi - Lê Lợi",
            roadName = "Đồng Khởi, Q.1",
            lat = 10.7764,
            lng = 106.7034,
            type = AlertType.NO_PARKING,
            speedLimitKmh = 40,
            speedLimitCar = 40,
            speedLimitMoto = 40,
            applicableVehicles = ApplicableVehicles.CAR,
            alertRadiusMeters = 200f
        ),
        AlertPoint(
            id = "school_01",
            name = "Khu vực trường học Nguyễn Thị Minh Khai",
            roadName = "Điện Biên Phủ, Q.3",
            lat = 10.7798,
            lng = 106.6869,
            type = AlertType.SCHOOL_ZONE,
            speedLimitKmh = 40,
            speedLimitCar = 40,
            speedLimitMoto = 40,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 220f
        ),
        AlertPoint(
            id = "noentry_01",
            name = "Đường một chiều cấm đi ngược chiều Pasteur",
            roadName = "Pasteur - Lê Lợi, Q.1",
            lat = 10.7744,
            lng = 106.6996,
            type = AlertType.NO_ENTRY,
            speedLimitKmh = 40,
            speedLimitCar = 40,
            speedLimitMoto = 40,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 180f
        ),
        AlertPoint(
            id = "light_bt_01",
            name = "Đèn đỏ vòng xoay Quách Thị Trang - Bến Thành",
            roadName = "Lê Lợi - Trần Hưng Đạo, Q.1",
            lat = 10.7725,
            lng = 106.6980,
            type = AlertType.TRAFFIC_LIGHT,
            speedLimitKmh = 40,
            speedLimitCar = 40,
            speedLimitMoto = 40,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 200f
        ),
        AlertPoint(
            id = "nvl_01",
            name = "Đại lộ Nguyễn Văn Linh (Ô tô 80 / Xe máy 50 km/h)",
            roadName = "Nguyễn Văn Linh, Q.7",
            lat = 10.7294,
            lng = 106.7058,
            type = AlertType.SPEED_ZONE,
            speedLimitKmh = 70,
            speedLimitCar = 80,
            speedLimitMoto = 50,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 400f
        ),
        AlertPoint(
            id = "nvl_inter_01",
            name = "Giao lộ nguy hiểm Nguyễn Văn Linh - Nguyễn Hữu Thọ",
            roadName = "Nguyễn Văn Linh, Q.7",
            lat = 10.7289,
            lng = 106.7010,
            type = AlertType.DANGEROUS_INTERSECTION,
            speedLimitKmh = 50,
            speedLimitCar = 50,
            speedLimitMoto = 50,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 300f
        ),

        // === Hà Nội ===
        AlertPoint(
            id = "cam_hn_01",
            name = "Camera phạt nguội Ngã tư Sở",
            roadName = "Nguyễn Trãi - Tây Sơn, Hà Nội",
            lat = 21.0033,
            lng = 105.8201,
            type = AlertType.RED_LIGHT_CAMERA,
            speedLimitKmh = 50,
            speedLimitCar = 50,
            speedLimitMoto = 50,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 320f
        ),
        AlertPoint(
            id = "speed_hn_01",
            name = "Võ Chí Công (Làn ô tô 80 / Làn xe máy 60 km/h)",
            roadName = "Võ Chí Công, Q. Tây Hồ, Hà Nội",
            lat = 21.0645,
            lng = 105.8058,
            type = AlertType.SPEED_ZONE,
            speedLimitKmh = 60,
            speedLimitCar = 80,
            speedLimitMoto = 60,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 350f
        ),

        // === Khu đông dân cư (R.420 / R.421), Đường 1 chiều (I.407a), Đường 2 chiều (W.204) & Biển cấm (P.101–P.131a) ===
        AlertPoint(
            id = "res_ch_01",
            name = "Bắt đầu khu đông dân cư Cộng Hòa - Tân Bình",
            roadName = "Đường Cộng Hòa, Q. Tân Bình",
            lat = 10.8024,
            lng = 106.6540,
            type = AlertType.RESIDENTIAL_ENTER,
            speedLimitKmh = 50,
            speedLimitCar = 50,
            speedLimitMoto = 50,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 240f
        ),
        AlertPoint(
            id = "oneway_hvt_01",
            name = "Đường một chiều Hoàng Văn Thụ (hướng Lăng Cha Cả)",
            roadName = "Hoàng Văn Thụ, Q. Tân Bình",
            lat = 10.8039,
            lng = 106.6562,
            type = AlertType.ONE_WAY_ROAD,
            speedLimitKmh = 50,
            speedLimitCar = 50,
            speedLimitMoto = 50,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 220f
        ),
        AlertPoint(
            id = "twoway_ts_01",
            name = "Đoạn chuyển đường hai chiều Trường Sơn - Hồng Hà",
            roadName = "Trường Sơn, Q. Tân Bình",
            lat = 10.8096,
            lng = 106.6615,
            type = AlertType.TWO_WAY_ROAD,
            speedLimitKmh = 50,
            speedLimitCar = 50,
            speedLimitMoto = 50,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 240f
        ),
        AlertPoint(
            id = "nostop_ts_02",
            name = "Cấm dừng và cấm đỗ xe trục ra vào Tân Sơn Nhất",
            roadName = "Trường Sơn, Q. Tân Bình",
            lat = 10.8114,
            lng = 106.6628,
            type = AlertType.NO_STOPPING,
            speedLimitKmh = 40,
            speedLimitCar = 40,
            speedLimitMoto = 40,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 220f
        ),
        AlertPoint(
            id = "nopark_ch_01",
            name = "Cấm đỗ xe trước khu vực Pico Plaza Cộng Hòa",
            roadName = "Cộng Hòa, Q. Tân Bình",
            lat = 10.8006,
            lng = 106.6508,
            type = AlertType.NO_PARKING,
            speedLimitKmh = 50,
            speedLimitCar = 50,
            speedLimitMoto = 50,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 210f
        ),
        AlertPoint(
            id = "notruck_ch_01",
            name = "Cấm xe tải lưu thông vào nội đô trục Cộng Hòa",
            roadName = "Cộng Hòa, Q. Tân Bình",
            lat = 10.8048,
            lng = 106.6435,
            type = AlertType.NO_TRUCK,
            speedLimitKmh = 50,
            speedLimitCar = 50,
            speedLimitMoto = 50,
            applicableVehicles = ApplicableVehicles.CAR,
            alertRadiusMeters = 260f
        ),
        AlertPoint(
            id = "oneway_nkk_01",
            name = "Đường một chiều Nam Kỳ Khởi Nghĩa (hướng về Q.1)",
            roadName = "Nam Kỳ Khởi Nghĩa, Q.3 - Q.1",
            lat = 10.7852,
            lng = 106.6884,
            type = AlertType.ONE_WAY_ROAD,
            speedLimitKmh = 50,
            speedLimitCar = 50,
            speedLimitMoto = 50,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 240f
        ),
        AlertPoint(
            id = "oneway_dbp_01",
            name = "Đường một chiều Điện Biên Phủ (hướng Hàng Xanh)",
            roadName = "Điện Biên Phủ, Q.3 - Q.1",
            lat = 10.7885,
            lng = 106.6962,
            type = AlertType.ONE_WAY_ROAD,
            speedLimitKmh = 50,
            speedLimitCar = 50,
            speedLimitMoto = 50,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 240f
        ),
        AlertPoint(
            id = "oneway_vts_01",
            name = "Đường một chiều Võ Thị Sáu (hướng Công trường Dân Chủ)",
            roadName = "Võ Thị Sáu, Q.3",
            lat = 10.7834,
            lng = 106.6896,
            type = AlertType.ONE_WAY_ROAD,
            speedLimitKmh = 50,
            speedLimitCar = 50,
            speedLimitMoto = 50,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 240f
        ),
        AlertPoint(
            id = "twoway_cmt8_01",
            name = "Đường hai chiều Cách Mạng Tháng 8 (đoạn đông xe)",
            roadName = "Cách Mạng Tháng 8, Q.3 - Q.10",
            lat = 10.7790,
            lng = 106.6788,
            type = AlertType.TWO_WAY_ROAD,
            speedLimitKmh = 50,
            speedLimitCar = 50,
            speedLimitMoto = 50,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 240f
        ),
        AlertPoint(
            id = "prohib_nh_01",
            name = "Phố đi bộ Nguyễn Huệ — Đường cấm xe cơ giới",
            roadName = "Nguyễn Huệ, Q.1",
            lat = 10.7743,
            lng = 106.7035,
            type = AlertType.ROAD_PROHIBITED,
            speedLimitKmh = 30,
            speedLimitCar = 30,
            speedLimitMoto = 30,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 200f
        ),
        AlertPoint(
            id = "nocar_bv_01",
            name = "Cấm ô tô tuyến phố Bùi Viện - Đề Thám",
            roadName = "Bùi Viện, Q.1",
            lat = 10.7674,
            lng = 106.6939,
            type = AlertType.NO_CAR,
            speedLimitKmh = 30,
            speedLimitCar = 30,
            speedLimitMoto = 30,
            applicableVehicles = ApplicableVehicles.CAR,
            alertRadiusMeters = 200f
        ),
        AlertPoint(
            id = "nomoto_pl_01",
            name = "Cầu Phú Mỹ — Làn ngoài cấm xe máy đi vào",
            roadName = "Cầu Phú Mỹ, Q.7 - Thủ Đức",
            lat = 10.7455,
            lng = 106.7445,
            type = AlertType.NO_MOTORBIKE,
            speedLimitKmh = 60,
            speedLimitCar = 60,
            speedLimitMoto = 40,
            applicableVehicles = ApplicableVehicles.MOTO,
            alertRadiusMeters = 320f
        ),
        AlertPoint(
            id = "res_exit_xlhn_01",
            name = "Hết khu đông dân cư cửa ngõ Suối Tiên",
            roadName = "Xa lộ Hà Nội, TP. Thủ Đức",
            lat = 10.8655,
            lng = 106.8012,
            type = AlertType.RESIDENTIAL_EXIT,
            speedLimitKmh = 80,
            speedLimitCar = 90,
            speedLimitMoto = 70,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 320f
        ),
        AlertPoint(
            id = "res_hn_01",
            name = "Vào khu đông dân cư cửa ngõ Pháp Vân - Giải Phóng",
            roadName = "Giải Phóng, Q. Hoàng Mai, Hà Nội",
            lat = 20.9638,
            lng = 105.8424,
            type = AlertType.RESIDENTIAL_ENTER,
            speedLimitKmh = 50,
            speedLimitCar = 60,
            speedLimitMoto = 50,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 320f
        ),
        AlertPoint(
            id = "oneway_hn_01",
            name = "Đường một chiều Phố Huế (hướng về Hồ Hoàn Kiếm)",
            roadName = "Phố Huế, Q. Hai Bà Trưng, Hà Nội",
            lat = 21.0155,
            lng = 105.8515,
            type = AlertType.ONE_WAY_ROAD,
            speedLimitKmh = 50,
            speedLimitCar = 50,
            speedLimitMoto = 50,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 230f
        ),
        AlertPoint(
            id = "nostop_hn_01",
            name = "Cấm dừng đỗ khu vực Hồ Gươm - Đinh Tiên Hoàng",
            roadName = "Đinh Tiên Hoàng, Q. Hoàn Kiếm, Hà Nội",
            lat = 21.0289,
            lng = 105.8535,
            type = AlertType.NO_STOPPING,
            speedLimitKmh = 40,
            speedLimitCar = 40,
            speedLimitMoto = 40,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 220f
        ),
        AlertPoint(
            id = "nocar_hn_01",
            name = "Phố cổ Tạ Hiện — Cấm ô tô & đường cấm cuối tuần",
            roadName = "Tạ Hiện, Q. Hoàn Kiếm, Hà Nội",
            lat = 21.0341,
            lng = 105.8520,
            type = AlertType.NO_CAR,
            speedLimitKmh = 30,
            speedLimitCar = 30,
            speedLimitMoto = 30,
            applicableVehicles = ApplicableVehicles.CAR,
            alertRadiusMeters = 200f
        ),

        // === Ver 2.2: Mở rộng Camera phạt nguội, Phạt tốc độ & Biển cấm (TP.HCM, Hà Nội, Đà Nẵng) ===
        AlertPoint(
            id = "nouturn_ch_01",
            name = "Cấm quay đầu xe giao lộ Cộng Hòa - Ấp Bắc",
            roadName = "Đường Cộng Hòa, Q. Tân Bình",
            lat = 10.8051,
            lng = 106.6568,
            type = AlertType.NO_UTURN,
            speedLimitKmh = 50,
            speedLimitCar = 50,
            speedLimitMoto = 50,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 220f
        ),
        AlertPoint(
            id = "cam_ts_02",
            name = "Camera phạt nguội tốc độ đường Trường Sơn (Ô tô 50 / Xe máy 40)",
            roadName = "Trường Sơn, Q. Tân Bình",
            lat = 10.8080,
            lng = 106.6601,
            type = AlertType.SPEED_CAMERA,
            speedLimitKmh = 50,
            speedLimitCar = 50,
            speedLimitMoto = 40,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 320f
        ),
        AlertPoint(
            id = "noright_hvt_01",
            name = "Cấm rẽ phải giờ cao điểm Hoàng Văn Thụ - Phan Đình Giót",
            roadName = "Hoàng Văn Thụ, Q. Tân Bình",
            lat = 10.8018,
            lng = 106.6652,
            type = AlertType.NO_RIGHT_TURN,
            speedLimitKmh = 40,
            speedLimitCar = 40,
            speedLimitMoto = 40,
            applicableVehicles = ApplicableVehicles.CAR,
            alertRadiusMeters = 220f
        ),
        AlertPoint(
            id = "cam_qt_01",
            name = "Camera phạt nguội tốc độ & đèn đỏ Quang Trung - Phan Huy Ích",
            roadName = "Quang Trung, Q. Gò Vấp",
            lat = 10.8376,
            lng = 106.6472,
            type = AlertType.SPEED_CAMERA,
            speedLimitKmh = 50,
            speedLimitCar = 50,
            speedLimitMoto = 50,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 350f
        ),
        AlertPoint(
            id = "cam_qt_02",
            name = "Camera phạt nguội Ngã 5 Chuồng Chó - Nguyễn Oanh",
            roadName = "Quang Trung - Nguyễn Oanh, Q. Gò Vấp",
            lat = 10.8273,
            lng = 106.6791,
            type = AlertType.RED_LIGHT_CAMERA,
            speedLimitKmh = 50,
            speedLimitCar = 50,
            speedLimitMoto = 50,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 340f
        ),
        AlertPoint(
            id = "radar_ql1a_01",
            name = "Điểm bắn tốc độ Quốc lộ 1A - Ngã tư An Sương",
            roadName = "Quốc lộ 1A, Q.12",
            lat = 10.8442,
            lng = 106.6134,
            type = AlertType.MOBILE_RADAR,
            speedLimitKmh = 60,
            speedLimitCar = 60,
            speedLimitMoto = 50,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 420f
        ),
        AlertPoint(
            id = "noovertake_cm_01",
            name = "Cấm vượt trên cầu vượt & hầm chui An Sương",
            roadName = "Quốc lộ 22 - Trường Chinh, Q.12",
            lat = 10.8428,
            lng = 106.6152,
            type = AlertType.NO_OVERTAKING,
            speedLimitKmh = 50,
            speedLimitCar = 50,
            speedLimitMoto = 40,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 280f
        ),
        AlertPoint(
            id = "noleft_q1_01",
            name = "Cấm rẽ trái giao lộ Lê Duẩn - Hai Bà Trưng",
            roadName = "Lê Duẩn, Q.1",
            lat = 10.7812,
            lng = 106.7009,
            type = AlertType.NO_LEFT_TURN,
            speedLimitKmh = 40,
            speedLimitCar = 40,
            speedLimitMoto = 40,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 210f
        ),
        AlertPoint(
            id = "cam_hn_02",
            name = "Camera phạt nguội tốc độ Đại lộ Thăng Long (Ô tô 100)",
            roadName = "Đại lộ Thăng Long, Hà Nội",
            lat = 21.0072,
            lng = 105.7595,
            type = AlertType.SPEED_CAMERA,
            speedLimitKmh = 80,
            speedLimitCar = 100,
            speedLimitMoto = 60,
            applicableVehicles = ApplicableVehicles.CAR,
            alertRadiusMeters = 500f
        ),
        AlertPoint(
            id = "cam_hn_03",
            name = "Camera phạt nguội lấn làn & đèn đỏ Phạm Hùng - Khuất Duy Tiến",
            roadName = "Phạm Hùng, Q. Cầu Giấy, Hà Nội",
            lat = 21.0068,
            lng = 105.7924,
            type = AlertType.LANE_CAMERA,
            speedLimitKmh = 50,
            speedLimitCar = 60,
            speedLimitMoto = 50,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 360f
        ),
        AlertPoint(
            id = "nouturn_hn_01",
            name = "Cấm quay đầu & cấm rẽ trái Ngã tư Trần Duy Hưng - Hoàng Minh Giám",
            roadName = "Trần Duy Hưng, Q. Cầu Giấy, Hà Nội",
            lat = 21.0086,
            lng = 105.7998,
            type = AlertType.NO_UTURN,
            speedLimitKmh = 50,
            speedLimitCar = 50,
            speedLimitMoto = 50,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 240f
        ),
        AlertPoint(
            id = "cam_dn_01",
            name = "Camera phạt nguội tốc độ & vượt đèn đỏ Nguyễn Văn Linh - Cầu Rồng",
            roadName = "Nguyễn Văn Linh, Q. Hải Châu, Đà Nẵng",
            lat = 16.0609,
            lng = 108.2216,
            type = AlertType.SPEED_CAMERA,
            speedLimitKmh = 50,
            speedLimitCar = 50,
            speedLimitMoto = 50,
            applicableVehicles = ApplicableVehicles.ALL,
            alertRadiusMeters = 350f
        )
    )

    val demoDestination = GeoCoordinate(lat = 10.8132, lng = 106.6635)
    const val DEMO_DESTINATION_NAME = "Sân bay Tân Sơn Nhất"

    val demoRouteWaypoints: List<GeoCoordinate> = listOf(
        GeoCoordinate(10.8002, 106.6496),
        GeoCoordinate(10.8015, 106.6524),
        GeoCoordinate(10.8034, 106.6550),
        GeoCoordinate(10.8060, 106.6580),
        GeoCoordinate(10.8086, 106.6606),
        GeoCoordinate(10.8109, 106.6623),
        GeoCoordinate(10.8132, 106.6635)
    )

    fun isCustomSource(point: AlertPoint): Boolean = point.source == AlertSource.USER_CUSTOM
}
