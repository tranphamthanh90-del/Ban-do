package com.example.data

import com.example.model.AlertPoint
import com.example.model.AlertType
import com.example.model.GeoCoordinate

object AlertPointsRepository {

    val defaultCenter = GeoCoordinate(lat = 10.8015, lng = 106.6524)

    val points: List<AlertPoint> = listOf(
        // Core sample corridor points (Ngã tư Cộng Hòa -> Sân bay Tân Sơn Nhất)
        AlertPoint(
            id = "cam_01",
            name = "Camera phạt nguội Ngã tư Cộng Hòa",
            roadName = "Đường Cộng Hòa, Q. Tân Bình",
            lat = 10.8015,
            lng = 106.6524,
            type = AlertType.SPEED_CAMERA,
            speedLimitKmh = 50,
            alertRadiusMeters = 350f
        ),
        AlertPoint(
            id = "speed_01",
            name = "Khu dân cư giới hạn 50 km/h",
            roadName = "Cộng Hòa - Hoàng Hoa Thám",
            lat = 10.8060,
            lng = 106.6580,
            type = AlertType.SPEED_ZONE,
            speedLimitKmh = 50,
            alertRadiusMeters = 250f
        ),
        AlertPoint(
            id = "nostop_01",
            name = "Đoạn đường cấm dừng đỗ sân bay Tân Sơn Nhất",
            roadName = "Đường Trường Sơn, Q. Tân Bình",
            lat = 10.8132,
            lng = 106.6635,
            type = AlertType.NO_STOPPING,
            speedLimitKmh = 40,
            alertRadiusMeters = 180f
        ),
        // Major Ho Chi Minh City enforcement & speed points
        AlertPoint(
            id = "cam_02",
            name = "Camera giám sát Vòng xoay Lăng Cha Cả",
            roadName = "Hoàng Văn Thụ, Q. Tân Bình",
            lat = 10.8007,
            lng = 106.6626,
            type = AlertType.SPEED_CAMERA,
            speedLimitKmh = 50,
            alertRadiusMeters = 300f
        ),
        AlertPoint(
            id = "speed_02",
            name = "Đoạn đường giới hạn 60 km/h Trường Chinh",
            roadName = "Đường Trường Chinh, Q. Tân Bình",
            lat = 10.8058,
            lng = 106.6392,
            type = AlertType.SPEED_ZONE,
            speedLimitKmh = 60,
            alertRadiusMeters = 300f
        ),
        AlertPoint(
            id = "nostop_02",
            name = "Khu vực cấm dừng cổng Bệnh viện Thống Nhất",
            roadName = "Lý Thường Kiệt - Cách Mạng Tháng 8",
            lat = 10.7916,
            lng = 106.6531,
            type = AlertType.NO_STOPPING,
            speedLimitKmh = 40,
            alertRadiusMeters = 200f
        ),
        AlertPoint(
            id = "cam_03",
            name = "Camera phạt nguội Ngã tư Hàng Xanh",
            roadName = "Điện Biên Phủ, Q. Bình Thạnh",
            lat = 10.8012,
            lng = 106.7113,
            type = AlertType.SPEED_CAMERA,
            speedLimitKmh = 50,
            alertRadiusMeters = 350f
        ),
        AlertPoint(
            id = "cam_04",
            name = "Camera đo tốc độ Đại lộ Mai Chí Thọ",
            roadName = "Mai Chí Thọ, TP. Thủ Đức",
            lat = 10.7825,
            lng = 106.7368,
            type = AlertType.SPEED_CAMERA,
            speedLimitKmh = 60,
            alertRadiusMeters = 400f
        ),
        AlertPoint(
            id = "cam_05",
            name = "Camera phạt nguội Nam Kỳ Khởi Nghĩa",
            roadName = "Nam Kỳ Khởi Nghĩa - Nguyễn Văn Trỗi, Q.3",
            lat = 10.7918,
            lng = 106.6808,
            type = AlertType.SPEED_CAMERA,
            speedLimitKmh = 50,
            alertRadiusMeters = 300f
        ),
        AlertPoint(
            id = "nostop_03",
            name = "Cấm dừng đỗ khu vực Chợ Bến Thành",
            roadName = "Lê Lợi - Trần Hưng Đạo, Q.1",
            lat = 10.7725,
            lng = 106.6980,
            type = AlertType.NO_STOPPING,
            speedLimitKmh = 40,
            alertRadiusMeters = 220f
        ),
        AlertPoint(
            id = "speed_03",
            name = "Đại lộ Võ Văn Kiệt giới hạn 60 km/h",
            roadName = "Võ Văn Kiệt, Q.1 - Q.5",
            lat = 10.7589,
            lng = 106.6879,
            type = AlertType.SPEED_ZONE,
            speedLimitKmh = 60,
            alertRadiusMeters = 350f
        ),
        // Major Hanoi enforcement points
        AlertPoint(
            id = "cam_hn_01",
            name = "Camera phạt nguội Ngã tư Sở",
            roadName = "Nguyễn Trãi - Tây Sơn, Hà Nội",
            lat = 21.0033,
            lng = 105.8201,
            type = AlertType.SPEED_CAMERA,
            speedLimitKmh = 50,
            alertRadiusMeters = 320f
        ),
        AlertPoint(
            id = "speed_hn_01",
            name = "Võ Chí Công giới hạn 60 km/h",
            roadName = "Võ Chí Công, Q. Tây Hồ, Hà Nội",
            lat = 21.0645,
            lng = 105.8058,
            type = AlertType.SPEED_ZONE,
            speedLimitKmh = 60,
            alertRadiusMeters = 350f
        )
    )

    val demoDestination = GeoCoordinate(lat = 10.8132, lng = 106.6635)
    const val DEMO_DESTINATION_NAME = "Sân bay Tân Sơn Nhất"

    // Fallback waypoints when offline
    val demoRouteWaypoints: List<GeoCoordinate> = listOf(
        GeoCoordinate(10.8002, 106.6496),
        GeoCoordinate(10.8015, 106.6524),
        GeoCoordinate(10.8034, 106.6550),
        GeoCoordinate(10.8060, 106.6580),
        GeoCoordinate(10.8086, 106.6606),
        GeoCoordinate(10.8109, 106.6623),
        GeoCoordinate(10.8132, 106.6635)
    )
}
