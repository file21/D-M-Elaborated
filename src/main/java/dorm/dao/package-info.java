/**
 * Persistence boundary of the application.
 *
 * <p>This package defines repository/DAO interfaces (e.g. {@code UserRepository}) and CSV-backed
 * implementations (e.g. {@code CsvUserRepository}). The rest of the app (service/UI) must talk to
 * repositories rather than reading/writing CSV files directly.</p>
 *
 * <p>Design goal: keep IO and file-format details out of business logic.</p>
 */
package dorm.dao;
