package com.rtb.manageyourmoneybackend.recurring.repository;

import java.time.LocalDate;

public interface BillNextDueProjection {
    Long getBillId();
    LocalDate getNextDueDate();
}