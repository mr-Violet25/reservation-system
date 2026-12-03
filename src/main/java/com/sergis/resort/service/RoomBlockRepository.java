package com.sergis.resort.service;

import com.sergis.resort.model.RoomBlock;

import java.time.LocalDate;
import java.util.List;

/** Persistence for date-ranged maintenance blocks. */
public interface RoomBlockRepository {

    /** Blocks that end today or later, soonest first. */
    List<RoomBlock> upcoming(LocalDate from);

    List<RoomBlock> forRoom(int roomId);

    /** True when any block for the room overlaps {@code [from, to)}. */
    boolean overlaps(int roomId, LocalDate from, LocalDate to);

    int insert(int roomId, LocalDate from, LocalDate to, String reason, Integer createdBy);

    void delete(int id);
}
