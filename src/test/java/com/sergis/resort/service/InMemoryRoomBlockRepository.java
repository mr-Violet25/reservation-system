package com.sergis.resort.service;

import com.sergis.resort.model.RoomBlock;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** In-memory {@link RoomBlockRepository} with the same half-open overlap semantics as SQL. */
final class InMemoryRoomBlockRepository implements RoomBlockRepository {

    private final Map<Integer, RoomBlock> blocks = new LinkedHashMap<>();
    private int nextId = 1;

    RoomBlock seed(int roomId, String roomName, LocalDate from, LocalDate to, String reason) {
        RoomBlock block = new RoomBlock(nextId++, roomId, roomName, from, to, reason,
                "Test", LocalDateTime.now());
        blocks.put(block.id(), block);
        return block;
    }

    @Override
    public List<RoomBlock> upcoming(LocalDate from) {
        List<RoomBlock> result = new ArrayList<>();
        blocks.values().stream()
                .filter(block -> block.endDate().isAfter(from))
                .sorted((a, b) -> a.startDate().compareTo(b.startDate()))
                .forEach(result::add);
        return result;
    }

    @Override
    public List<RoomBlock> forRoom(int roomId) {
        return blocks.values().stream()
                .filter(block -> block.roomId() == roomId)
                .toList();
    }

    @Override
    public boolean overlaps(int roomId, LocalDate from, LocalDate to) {
        return blocks.values().stream()
                .filter(block -> block.roomId() == roomId)
                .anyMatch(block -> block.overlaps(from, to));
    }

    @Override
    public int insert(int roomId, LocalDate from, LocalDate to, String reason,
                      Integer createdBy) {
        RoomBlock block = new RoomBlock(nextId++, roomId, "Room " + roomId, from, to, reason,
                "Test", LocalDateTime.now());
        blocks.put(block.id(), block);
        return block.id();
    }

    @Override
    public void delete(int id) {
        blocks.remove(id);
    }
}
