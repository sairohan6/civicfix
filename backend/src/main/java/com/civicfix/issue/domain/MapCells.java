package com.civicfix.issue.domain;

import com.civicfix.common.memory.Memory;
import com.civicfix.common.memory.Remembered;
import com.civicfix.issue.data.CivicIssueRepository;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * The issues of the whole map, counted in small squares. Adding up a few thousand squares answers any wide
 * view at once, however many issues there are. An issue belongs to a view if the middle of its square does,
 * so at the edge of a view the numbers can be off by part of a square.
 */
@Component
class MapCells {

    /** In degrees: about 550 metres. */
    private static final double SIZE = 0.005;

    /** Below this many squares across, the edge would matter. Then the database counts exactly. */
    private static final int FEWEST_ACROSS = 10;

    private record Area(int column, int row) {}

    private record Cell(long categoryId, IssueStatus status, long count, double latitude, double longitude) {}

    private final Remembered<String, List<Cell>> cells;

    MapCells(CivicIssueRepository issues, Memory memory) {
        this.cells = memory.of(all -> issues.countInCells(SIZE).stream()
                // Copied, because every read of a row object goes through reflection: ten times slower.
                .map(row -> new Cell(row.getCategoryId(), row.getStatus(), row.getCount(), row.getLatitude(), row.getLongitude()))
                .toList());
    }

    boolean suit(MapBox box) {
        return Math.min(box.east() - box.west(), box.north() - box.south()) >= FEWEST_ACROSS * SIZE;
    }

    List<MapGroup> groups(MapBox box, Set<IssueStatus> statuses, Long categoryId, int columns, int rows) {
        Map<Area, List<Cell>> areas = cells.get("all").stream()
                .filter(cell -> statuses.contains(cell.status()))
                .filter(cell -> categoryId == null || categoryId == cell.categoryId())
                .filter(cell -> cell.longitude() >= box.west() && cell.longitude() <= box.east()
                        && cell.latitude() >= box.south() && cell.latitude() <= box.north())
                .collect(Collectors.groupingBy(cell -> new Area(
                        part(cell.longitude(), box.west(), box.east(), columns),
                        part(cell.latitude(), box.south(), box.north(), rows))));
        return areas.values().stream().map(MapCells::merge).toList();
    }

    private static int part(double value, double from, double to, int parts) {
        return (int) ((value - from) / (to - from) * parts);
    }

    private static MapGroup merge(Collection<Cell> cells) {
        long count = cells.stream().mapToLong(Cell::count).sum();
        return new MapGroup(count,
                cells.stream().mapToDouble(c -> c.latitude() * c.count()).sum() / count,
                cells.stream().mapToDouble(c -> c.longitude() * c.count()).sum() / count);
    }
}
