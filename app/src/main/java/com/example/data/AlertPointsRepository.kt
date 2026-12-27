package com.example.data

import com.example.model.AlertPoint
import com.example.model.AlertType
import com.example.model.GeoCoordinate

object AlertPointsRepository {

    val defaultCenter = GeoCoordinate(lat = 10.8065, lng = 106.6580)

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
        // Additional realistic Ho Chi Minh City traffic enforcement points
        AlertPoint(
            id = "cam_02",
            name = "Camera giám sát giao lộ Hoàng Văn Thụ",
            roadName = "Vòng xoay Lăng Cha Cả",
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
        )
    )

    // Smooth corridor waypoints connecting Cộng Hòa -> Khu dân cư 50 km/h -> Sân bay Tân Sơn Nhất
    val demoRouteWaypoints: List<GeoCoordinate> = listOf(
        GeoCoordinate(10.8002, 106.6496),
        GeoCoordinate(10.8015, 106.6524), // cam_01
        GeoCoordinate(10.8034, 106.6550),
        GeoCoordinate(10.8060, 106.6580), // speed_01
        GeoCoordinate(10.8086, 106.6606),
        GeoCoordinate(10.8109, 106.6623),
        GeoCoordinate(10.8132, 106.6635), // nostop_01
        GeoCoordinate(10.8152, 106.6644)
    )
}
