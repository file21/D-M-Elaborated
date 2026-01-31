# /data folder

This folder is the application's *persistence layer* (CSV files).
The Java code treats these as a tiny “database”.

Important behavior:
- Repositories load the full CSV into memory
- Modify objects in memory
- Rewrite the entire CSV back to disk

## Files
- `users.csv` — login accounts (username, password, role)
- `students.csv` — student profiles (ID, name, gender, college, etc.)
- `applications.csv` — dorm applications (phase 1+2 fields, status, assigned building)
- `announcements.csv` — announcements posted by admin/owner
- `messages.csv` — messages between students and admin (with read tracking)

If you delete a CSV file, the repository may recreate it (depending on repository implementation).
