MERGE INTO leave_type t
USING (
    SELECT 'ANNUAL' AS leave_code, 'Nghỉ phép năm' AS leave_name, 'Y' AS paid_flag, 'ACTIVE' AS status FROM dual
    UNION ALL
    SELECT 'SICK', 'Nghỉ ốm có giấy bác sĩ', 'Y', 'ACTIVE' FROM dual
    UNION ALL
    SELECT 'PERSONAL', 'Nghỉ việc riêng có lương', 'Y', 'ACTIVE' FROM dual
    UNION ALL
    SELECT 'UNPAID', 'Nghỉ không lương', 'N', 'ACTIVE' FROM dual
) s
ON (t.leave_code = s.leave_code)
WHEN NOT MATCHED THEN
    INSERT (leave_code, leave_name, paid_flag, status)
    VALUES (s.leave_code, s.leave_name, s.paid_flag, s.status);
