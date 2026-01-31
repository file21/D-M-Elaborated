package dorm.dao;

import dorm.model.Announcement;

import java.util.List;
/**
 * Repository interface for announcement persistence operations.
 * <ul>
 * <li>Defines the methods the service layer relies on</li>
 * </ul>
 */


public interface AnnouncementRepository {
    List<Announcement> findAll();
    void save(Announcement announcement);
    void update(Announcement announcement);
    void delete(Announcement announcement);
}
