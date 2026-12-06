# SOEN342-Project

Appointment Tracking System — Java CLI.

## Team

> **Emile Ghattas** 		(id: 40282552)			*aka. @EmileGhattas*
>
> **Manlai Munkhbold**	(id: 40282487)			*aka. @ManlaiM*
>
> **Nada Ouriachi**			(id: 40317294)			*aka. @nadaouriachi*

See [Contributions.md](Contributions.md) for what each member worked on.

## Run

Requires JDK 11+. From the repository root:

```
javac -cp "lib/*" -sourcepath src -d out src/App.java
```

Then on macOS / Linux:
```
java -cp "out:lib/*" App
```

Or on Windows:
```
java -cp "out;lib/*" App
```

IntelliJ: add `lib/` as a library (Project Structure → Libraries), then run `src/App.java`.

Everything is saved in `data/appointment_tracking.db`. Delete that file to start over.


**Three kinds of users can interact with the system**: Administrative Staff, Healthcare Professionals and Patients.

### First run/log in as an Administrative Staff

The system starts with nothing in memory:

1. At the login menu, choose **2. Create the first administrator**, then log in with that id.
2. **4. Import/export CSV → 1. Import availabilities**, and enter `availabilities.csv`
3. **16. Register medical service** to add services and **5. Register patient** to add patients.
   A service's required resources are picked from the list of predefined resources (rooms, equipment and human roles such as Nurse), which the system saves on its first run.

### Log in as a HealthCare Professional
- Use the id listed by the system after Import and the password `changeit`

### Log in as a Patient
- Use the id and password chosen during Register patient