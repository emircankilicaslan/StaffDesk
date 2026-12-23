package com.staffdesk.repository;

import com.staffdesk.domain.LeaveRequest;
import com.staffdesk.domain.LeaveStatus;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LeaveRequestRepository extends JpaRepository<LeaveRequest, Long>, JpaSpecificationExecutor<LeaveRequest> {

    /** Aynı personelin, verilen aralıkla çakışan (bekleyen/onaylı) başka izni var mı? */
    @Query("""
            select count(l) > 0 from LeaveRequest l
            where l.employee.id = :employeeId
              and l.status in :statuses
              and l.startDate <= :end and l.endDate >= :start
            """)
    boolean existsOverlap(@Param("employeeId") Long employeeId, @Param("start") LocalDate start,
            @Param("end") LocalDate end, @Param("statuses") Collection<LeaveStatus> statuses);

    /** Talebi yazma kilidiyle okur: eş zamanlı onay, ret ve iptal sıraya girer, ikincisi güncel durumu görür. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from LeaveRequest l where l.id = :id")
    Optional<LeaveRequest> findByIdForUpdate(@Param("id") Long id);

    /** Verilen aralıkla kesişen, verilen durumdaki yıllık izinler (yıl sınırını aşanlar dahil). */
    @Query("""
            select l from LeaveRequest l
            where l.employee.id = :employeeId
              and l.type = com.staffdesk.domain.LeaveType.ANNUAL
              and l.status = :status
              and l.startDate <= :to and l.endDate >= :from
            """)
    List<LeaveRequest> findAnnualOverlapping(@Param("employeeId") Long employeeId, @Param("status") LeaveStatus status,
            @Param("from") LocalDate from, @Param("to") LocalDate to);

    Page<LeaveRequest> findByEmployeeId(Long employeeId, Pageable pageable);

    Page<LeaveRequest> findByStatus(LeaveStatus status, Pageable pageable);

    Page<LeaveRequest> findByStatusAndEmployeeDepartmentId(LeaveStatus status, Long departmentId, Pageable pageable);
}
