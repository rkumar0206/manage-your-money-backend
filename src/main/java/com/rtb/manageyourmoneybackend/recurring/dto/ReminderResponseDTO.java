package com.rtb.manageyourmoneybackend.recurring.dto;

import com.rtb.manageyourmoneybackend.recurring.enums.ReminderChannel;
import com.rtb.manageyourmoneybackend.recurring.enums.ReminderRefType;
import com.rtb.manageyourmoneybackend.recurring.enums.ReminderStatus;
import com.rtb.manageyourmoneybackend.recurring.enums.ReminderType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReminderResponseDTO {

    private Long id;
    private ReminderType type;
    private ReminderRefType refType;
    private Long refId;
    private String title;
    private String message;
    private Instant remindAt;
    private ReminderStatus status;
    private ReminderChannel channel;
    private ReminderOccurrenceDTO occurrence;
    private Instant created;
    private Instant modified;
}