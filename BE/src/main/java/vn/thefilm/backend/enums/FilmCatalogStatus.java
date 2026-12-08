package vn.thefilm.backend.enums;

/**
 * Trạng thái phim suy ra để hiển thị trên cổng khách hàng.
 * Tên mỗi hằng số khớp mã cố định được lưu trong schema THEFILM.
 */
public enum FilmCatalogStatus {

    /** Có suất mở bán hôm nay, hoặc phim đã chiếu và còn lịch chiếu trong tương lai. */
    NOW_SHOWING,

    /** Có lịch chiếu tương lai nhưng phim chưa bắt đầu vòng chiếu. */
    COMING_SOON,

    /** Phim đã duyệt nhưng chưa có lịch chiếu được lập hoặc công bố. */
    NOT_SCHEDULED,

    /** Phim đã có lịch chiếu trước đây nhưng hiện không có suất hôm nay hoặc lịch tương lai. */
    APPROVED;
}
