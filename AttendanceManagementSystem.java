import javax.swing.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.sql.*;
import java.util.*;
import java.util.List;
import java.util.stream.Collectors;

public class AttendanceManagementSystem {

    //  DATABASE CONNECTION  — exact same pattern as ShoppingCartApp
    static class DBConnection {
        static final String DRIVER   = "oracle.jdbc.driver.OracleDriver";
        static final String URL      = "jdbc:oracle:thin:@localhost:1522/XE";
        static final String USER     = "system";
        static final String PASSWORD = "sys";

        private static Connection connection;

        static Connection getConnection() throws SQLException {
            if (connection == null || connection.isClosed()) {
                try {
                    Class.forName(DRIVER);
                } catch (ClassNotFoundException e) {
                    throw new SQLException("ojdbc8.jar missing from classpath.\n" + e.getMessage());
                }
                connection = DriverManager.getConnection(URL, USER, PASSWORD);
                connection.setAutoCommit(true);
            }
            return connection;
        }
    }

    //  DATABASE LAYER
    //  NOTE: Tables must be created manually via schema_setup.sql
    static class DB {

        static void fatal(String m) {
            JOptionPane.showMessageDialog(null, m, "DB Error", JOptionPane.ERROR_MESSAGE);
            System.exit(1);
        }
        static void alert(SQLException e) {
            JOptionPane.showMessageDialog(null, "DB Error: " + e.getMessage(), "Database Error", JOptionPane.ERROR_MESSAGE);
        }

        static Admin getAdmin(String email) {
            try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(
                "SELECT admin_id,name,email,phone,password,position FROM ams_admins WHERE email=?")) {
                ps.setString(1, email);
                ResultSet rs = ps.executeQuery();
                if (rs.next()) return new Admin(rs.getString(1), rs.getString(2), rs.getString(3),
                        rs.getString(4), rs.getString(5), rs.getString(6));
            } catch (SQLException e) { alert(e); }
            return null;
        }
        static boolean adminExists(String email) {
            try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(
                "SELECT 1 FROM ams_admins WHERE email=?")) {
                ps.setString(1, email); return ps.executeQuery().next();
            } catch (SQLException e) { alert(e); return false; }
        }
        static boolean anyAdminExists() {
            try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(
                "SELECT 1 FROM ams_admins WHERE ROWNUM=1")) {
                return ps.executeQuery().next();
            } catch (SQLException e) { alert(e); return false; }
        }
        static void insertAdmin(Admin a) throws SQLException {
            try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(
                "INSERT INTO ams_admins(admin_id,name,email,phone,password,position) VALUES(?,?,?,?,?,?)")) {
                ps.setString(1, a.id); ps.setString(2, a.name); ps.setString(3, a.email);
                ps.setString(4, a.phone); ps.setString(5, a.password); ps.setString(6, a.position);
                ps.executeUpdate();
            }
        }
        static void updateAdmin(Admin a) throws SQLException {
            try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(
                "UPDATE ams_admins SET name=?,phone=?,position=?,password=? WHERE email=?")) {
                ps.setString(1, a.name); ps.setString(2, a.phone); ps.setString(3, a.position);
                ps.setString(4, a.password); ps.setString(5, a.email); ps.executeUpdate();
            }
        }

        static Map<String, Course> getAllCourses() {
            Map<String, Course> map = new LinkedHashMap<>();
            try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(
                "SELECT course_id,name FROM ams_courses ORDER BY course_id")) {
                ResultSet rs = ps.executeQuery();
                while (rs.next()) map.put(rs.getString(1), new Course(rs.getString(1), rs.getString(2)));
            } catch (SQLException e) { alert(e); }
            return map;
        }
        static boolean courseExists(String id) {
            try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(
                "SELECT 1 FROM ams_courses WHERE course_id=?")) {
                ps.setString(1, id); return ps.executeQuery().next();
            } catch (SQLException e) { alert(e); return false; }
        }
        static void insertCourse(Course c) throws SQLException {
            try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(
                "INSERT INTO ams_courses(course_id,name) VALUES(?,?)")) {
                ps.setString(1, c.id); ps.setString(2, c.name); ps.executeUpdate();
            }
        }
        static void updateCourse(Course c) throws SQLException {
            try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(
                "UPDATE ams_courses SET name=? WHERE course_id=?")) {
                ps.setString(1, c.name); ps.setString(2, c.id); ps.executeUpdate();
            }
        }
        static void deleteCourse(String id) throws SQLException {
            try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(
                "DELETE FROM ams_courses WHERE course_id=?")) {
                ps.setString(1, id);
                if (ps.executeUpdate() == 0) throw new SQLException("Course not found: " + id);
            }
        }
        static List<Course> getAllCoursesList() {
            return new ArrayList<>(getAllCourses().values());
        }

        static Faculty getFaculty(String email) {
            try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(
                "SELECT faculty_id,name,email,phone,password,position FROM ams_faculties WHERE email=?")) {
                ps.setString(1, email);
                ResultSet rs = ps.executeQuery();
                if (rs.next()) {
                    Faculty f = new Faculty(rs.getString(1), rs.getString(2), rs.getString(3),
                            rs.getString(4), rs.getString(5), rs.getString(6));
                    f.courseIds = getFacultyCourses(f.id);
                    return f;
                }
            } catch (SQLException e) { alert(e); }
            return null;
        }
        static List<Faculty> getAllFaculties() {
            List<Faculty> list = new ArrayList<>();
            try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(
                "SELECT faculty_id,name,email,phone,password,position FROM ams_faculties ORDER BY name")) {
                ResultSet rs = ps.executeQuery();
                while (rs.next()) {
                    Faculty f = new Faculty(rs.getString(1), rs.getString(2), rs.getString(3),
                            rs.getString(4), rs.getString(5), rs.getString(6));
                    f.courseIds = getFacultyCourses(f.id);
                    list.add(f);
                }
            } catch (SQLException e) { alert(e); }
            return list;
        }
        static List<String> getFacultyCourses(String fid) {
            List<String> ids = new ArrayList<>();
            try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(
                "SELECT course_id FROM ams_faculty_courses WHERE faculty_id=?")) {
                ps.setString(1, fid);
                ResultSet rs = ps.executeQuery();
                while (rs.next()) ids.add(rs.getString(1));
            } catch (SQLException e) { alert(e); }
            return ids;
        }
        static boolean facultyExists(String email) {
            try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(
                "SELECT 1 FROM ams_faculties WHERE email=?")) {
                ps.setString(1, email); return ps.executeQuery().next();
            } catch (SQLException e) { alert(e); return false; }
        }
        static void insertFaculty(Faculty f) throws SQLException {
            try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(
                "INSERT INTO ams_faculties(faculty_id,name,email,phone,password,position) VALUES(?,?,?,?,?,?)")) {
                ps.setString(1, f.id); ps.setString(2, f.name); ps.setString(3, f.email);
                ps.setString(4, f.phone); ps.setString(5, f.password); ps.setString(6, f.position);
                ps.executeUpdate();
            }
            replaceFacultyCourses(f.id, f.courseIds);
        }
        static void updateFaculty(Faculty f) throws SQLException {
            try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(
                "UPDATE ams_faculties SET name=?,phone=?,position=?,password=? WHERE email=?")) {
                ps.setString(1, f.name); ps.setString(2, f.phone); ps.setString(3, f.position);
                ps.setString(4, f.password); ps.setString(5, f.email); ps.executeUpdate();
            }
        }
        static void replaceFacultyCourses(String fid, List<String> cids) throws SQLException {
            try (PreparedStatement d = DBConnection.getConnection().prepareStatement(
                "DELETE FROM ams_faculty_courses WHERE faculty_id=?")) {
                d.setString(1, fid); d.executeUpdate();
            }
            try (PreparedStatement i = DBConnection.getConnection().prepareStatement(
                "INSERT INTO ams_faculty_courses(faculty_id,course_id) VALUES(?,?)")) {
                for (String c : cids) { i.setString(1, fid); i.setString(2, c); i.executeUpdate(); }
            }
        }
        static void deleteFaculty(String email) throws SQLException {
            try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(
                "DELETE FROM ams_faculties WHERE email=?")) {
                ps.setString(1, email);
                if (ps.executeUpdate() == 0) throw new SQLException("Faculty not found.");
            }
        }
        static List<Faculty> searchFaculties(String q) {
            List<Faculty> list = new ArrayList<>();
            String like = "%" + q.toLowerCase() + "%";
            try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(
                "SELECT faculty_id,name,email,phone,password,position FROM ams_faculties "
                + "WHERE LOWER(name) LIKE ? OR LOWER(email) LIKE ? ORDER BY name")) {
                ps.setString(1, like); ps.setString(2, like);
                ResultSet rs = ps.executeQuery();
                while (rs.next()) {
                    Faculty f = new Faculty(rs.getString(1), rs.getString(2), rs.getString(3),
                            rs.getString(4), rs.getString(5), rs.getString(6));
                    f.courseIds = getFacultyCourses(f.id);
                    list.add(f);
                }
            } catch (SQLException e) { alert(e); }
            return list;
        }

        static Student getStudent(String rollNo) {
            try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(
                "SELECT roll_no,name,email,phone,password FROM ams_students WHERE roll_no=?")) {
                ps.setString(1, rollNo);
                ResultSet rs = ps.executeQuery();
                if (rs.next()) {
                    Student s = new Student(rs.getString(1), rs.getString(2), rs.getString(3),
                            rs.getString(4), rs.getString(5));
                    s.enrolledCourseIds = getStudentCourses(s.rollNo);
                    s.attendance = getStudentAttendance(s.rollNo);
                    return s;
                }
            } catch (SQLException e) { alert(e); }
            return null;
        }
        static List<Student> getAllStudents() {
            List<Student> list = new ArrayList<>();
            try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(
                "SELECT roll_no,name,email,phone,password FROM ams_students ORDER BY name")) {
                ResultSet rs = ps.executeQuery();
                while (rs.next()) {
                    Student s = new Student(rs.getString(1), rs.getString(2), rs.getString(3),
                            rs.getString(4), rs.getString(5));
                    s.enrolledCourseIds = getStudentCourses(s.rollNo);
                    s.attendance = getStudentAttendance(s.rollNo);
                    list.add(s);
                }
            } catch (SQLException e) { alert(e); }
            return list;
        }
        static List<String> getStudentCourses(String rn) {
            List<String> ids = new ArrayList<>();
            try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(
                "SELECT course_id FROM ams_student_courses WHERE roll_no=?")) {
                ps.setString(1, rn);
                ResultSet rs = ps.executeQuery();
                while (rs.next()) ids.add(rs.getString(1));
            } catch (SQLException e) { alert(e); }
            return ids;
        }
        static Map<String, List<Boolean>> getStudentAttendance(String rn) {
            Map<String, List<Boolean>> map = new HashMap<>();
            try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(
                "SELECT course_id,present FROM ams_attendance WHERE roll_no=? ORDER BY att_date")) {
                ps.setString(1, rn);
                ResultSet rs = ps.executeQuery();
                while (rs.next())
                    map.computeIfAbsent(rs.getString(1), k -> new ArrayList<>()).add(rs.getInt(2) == 1);
            } catch (SQLException e) { alert(e); }
            return map;
        }
        static boolean studentExists(String rn) {
            try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(
                "SELECT 1 FROM ams_students WHERE roll_no=?")) {
                ps.setString(1, rn); return ps.executeQuery().next();
            } catch (SQLException e) { alert(e); return false; }
        }
        static void insertStudent(Student s) throws SQLException {
            try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(
                "INSERT INTO ams_students(roll_no,name,email,phone,password) VALUES(?,?,?,?,?)")) {
                ps.setString(1, s.rollNo); ps.setString(2, s.name); ps.setString(3, s.email);
                ps.setString(4, s.phone); ps.setString(5, s.password); ps.executeUpdate();
            }
            replaceStudentCourses(s.rollNo, s.enrolledCourseIds);
        }
        static void updateStudent(Student s) throws SQLException {
            try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(
                "UPDATE ams_students SET name=?,email=?,phone=?,password=? WHERE roll_no=?")) {
                ps.setString(1, s.name); ps.setString(2, s.email); ps.setString(3, s.phone);
                ps.setString(4, s.password); ps.setString(5, s.rollNo); ps.executeUpdate();
            }
        }
        static void replaceStudentCourses(String rn, List<String> cids) throws SQLException {
            try (PreparedStatement d = DBConnection.getConnection().prepareStatement(
                "DELETE FROM ams_student_courses WHERE roll_no=?")) {
                d.setString(1, rn); d.executeUpdate();
            }
            try (PreparedStatement i = DBConnection.getConnection().prepareStatement(
                "INSERT INTO ams_student_courses(roll_no,course_id) VALUES(?,?)")) {
                for (String c : cids) { i.setString(1, rn); i.setString(2, c); i.executeUpdate(); }
            }
        }
        static void deleteStudent(String rn) throws SQLException {
            try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(
                "DELETE FROM ams_students WHERE roll_no=?")) {
                ps.setString(1, rn);
                if (ps.executeUpdate() == 0) throw new SQLException("Student not found.");
            }
        }
        static List<Student> searchStudents(String q) {
            List<Student> list = new ArrayList<>();
            String like = "%" + q.toLowerCase() + "%";
            try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(
                "SELECT roll_no,name,email,phone,password FROM ams_students "
                + "WHERE LOWER(name) LIKE ? OR LOWER(roll_no) LIKE ? ORDER BY name")) {
                ps.setString(1, like); ps.setString(2, like);
                ResultSet rs = ps.executeQuery();
                while (rs.next()) {
                    Student s = new Student(rs.getString(1), rs.getString(2), rs.getString(3),
                            rs.getString(4), rs.getString(5));
                    s.enrolledCourseIds = getStudentCourses(s.rollNo);
                    s.attendance = getStudentAttendance(s.rollNo);
                    list.add(s);
                }
            } catch (SQLException e) { alert(e); }
            return list;
        }

        static void insertAttendance(String rn, String cid, boolean present) throws SQLException {
            try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(
                "INSERT INTO ams_attendance(roll_no,course_id,present) VALUES(?,?,?)")) {
                ps.setString(1, rn); ps.setString(2, cid); ps.setInt(3, present ? 1 : 0);
                ps.executeUpdate();
            }
        }
    }

    static class Admin   { String id, name, email, phone, password, position;
        Admin(String id, String n, String e, String p, String pw, String pos) { this.id=id; name=n; email=e; phone=p; password=pw; position=pos; } }
    static class Faculty { String id, name, email, phone, password, position; List<String> courseIds = new ArrayList<>();
        Faculty(String id, String n, String e, String p, String pw, String pos) { this.id=id; name=n; email=e; phone=p; password=pw; position=pos; } }
    static class Student { String rollNo, name, email, phone, password; List<String> enrolledCourseIds = new ArrayList<>(); Map<String, List<Boolean>> attendance = new HashMap<>();
        Student(String r, String n, String e, String p, String pw) { rollNo=r; name=n; email=e; phone=p; password=pw; } }
    static class Course  { String id, name; Course(String i, String n) { id=i; name=n; } }

    static Map<String, Course> courses() { return DB.getAllCourses(); }

    static final Color PRI=new Color(41,128,185), PRI_D=new Color(21,67,96), ACC=new Color(39,174,96),
        DNG=new Color(192,57,43), WRN=new Color(243,156,18), BG=new Color(236,240,241),
        TXT=new Color(44,62,80), TXL=new Color(127,140,141), SBG=new Color(30,39,46), SHV=new Color(52,73,94);

    static JButton btn(String t, Color c) {
        JButton b = new JButton(t); b.setBackground(c); b.setForeground(Color.WHITE);
        b.setFont(new Font("Segoe UI", Font.BOLD, 13)); b.setFocusPainted(false); b.setBorderPainted(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)); b.setBorder(BorderFactory.createEmptyBorder(10, 20, 10, 20));
        b.addMouseListener(new MouseAdapter() {
            public void mouseEntered(MouseEvent e) { b.setBackground(c.darker()); }
            public void mouseExited(MouseEvent e) { b.setBackground(c); }
        }); return b;
    }
    static JTextField tf() { JTextField f = new JTextField(20); f.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        f.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(189,195,199),1,true), BorderFactory.createEmptyBorder(8,10,8,10))); return f; }
    static JPasswordField pf() { JPasswordField f = new JPasswordField(20); f.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        f.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(189,195,199),1,true), BorderFactory.createEmptyBorder(8,10,8,10))); return f; }
    static JLabel lbl(String t, int s, int sz, Color c) { JLabel l = new JLabel(t); l.setFont(new Font("Segoe UI", s, sz)); l.setForeground(c); return l; }
    static JLabel title(String t) { return lbl(t, Font.BOLD, 22, TXT); }
    static JLabel fl(String t) { return lbl(t, Font.BOLD, 12, TXT); }
    static void err(Component p, String m) { JOptionPane.showMessageDialog(p, m, "Error", JOptionPane.ERROR_MESSAGE); }
    static void ok(Component p, String m) { JOptionPane.showMessageDialog(p, m, "Success", JOptionPane.INFORMATION_MESSAGE); }
    static String gid(String px) { return px + String.format("%03d", (int)(Math.random()*900)+100); }
    static String courseNames(List<String> ids) { Map<String, Course> cs = courses(); return ids.stream().map(id -> { Course c = cs.get(id); return c != null ? c.name : id; }).collect(Collectors.joining(", ")); }

    static JButton sideBtn(String t, Runnable r) {
        JButton b = new JButton(t); b.setFont(new Font("Segoe UI", Font.PLAIN, 13)); b.setForeground(new Color(189,195,199));
        b.setBackground(SBG); b.setBorderPainted(false); b.setFocusPainted(false);
        b.setHorizontalAlignment(SwingConstants.LEFT); b.setBorder(BorderFactory.createEmptyBorder(12, 20, 12, 20));
        b.setMaximumSize(new Dimension(220, 44)); b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.addMouseListener(new MouseAdapter() {
            public void mouseEntered(MouseEvent e) { b.setBackground(SHV); b.setForeground(Color.WHITE); }
            public void mouseExited(MouseEvent e) { b.setBackground(SBG); b.setForeground(new Color(189,195,199)); }
        });
        b.addActionListener(e -> r.run()); return b;
    }

    static JPanel sidebar(String title, Color hdrBg, String[][] items, Runnable[] actions, Runnable logout) {
        JPanel sb = new JPanel(); sb.setLayout(new BoxLayout(sb, BoxLayout.Y_AXIS)); sb.setBackground(SBG); sb.setPreferredSize(new Dimension(220, 0));
        JLabel logo = lbl("  " + title, Font.BOLD, 15, Color.WHITE); logo.setBorder(BorderFactory.createEmptyBorder(18, 12, 18, 12));
        logo.setOpaque(true); logo.setBackground(hdrBg); logo.setMaximumSize(new Dimension(220, 55)); sb.add(logo);
        for (int i = 0; i < items.length; i++) { final int fi = i; sb.add(sideBtn(items[i][0], actions[fi])); }
        sb.add(Box.createVerticalGlue());
        JButton lo = btn("Logout", DNG); lo.setMaximumSize(new Dimension(220, 42)); lo.addActionListener(e -> logout.run());
        sb.add(lo); sb.add(Box.createVerticalStrut(12)); return sb;
    }

    static JPanel formPanel(String t) {
        JPanel p = new JPanel(new BorderLayout(10, 10)); p.setBackground(Color.WHITE);
        p.setBorder(BorderFactory.createEmptyBorder(25, 30, 25, 30));
        JLabel tl = title(t); JSeparator sep = new JSeparator(); sep.setForeground(new Color(220, 220, 220));
        JPanel top = new JPanel(new BorderLayout(0, 8)); top.setOpaque(false); top.add(tl, BorderLayout.NORTH); top.add(sep, BorderLayout.SOUTH);
        p.add(top, BorderLayout.NORTH); return p;
    }

    static void styleTable(JTable t, Color h) {
        t.setFont(new Font("Segoe UI", Font.PLAIN, 13)); t.setRowHeight(30);
        t.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 13));
        t.getTableHeader().setBackground(h); t.getTableHeader().setForeground(Color.WHITE);
        t.setGridColor(new Color(230, 230, 230)); t.setSelectionBackground(h.brighter());
        t.setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);
    }

    static JPanel courseCheckboxPanel(Map<String, JCheckBox> out, List<String> selected) {
        JPanel cp = new JPanel(new FlowLayout(FlowLayout.LEFT)); cp.setOpaque(false);
        courses().values().forEach(c -> {
            JCheckBox x = new JCheckBox(c.id + " - " + c.name);
            x.setSelected(selected != null && selected.contains(c.id));
            x.setOpaque(false); x.setFont(new Font("Segoe UI", Font.PLAIN, 12));
            out.put(c.id, x); cp.add(x);
        });
        if (out.isEmpty()) cp.add(lbl("No courses yet. Add courses first.", Font.ITALIC, 12, DNG));
        return cp;
    }

    public static void main(String[] args) {
        try { DBConnection.getConnection(); }
        catch (SQLException e) {
            JOptionPane.showMessageDialog(null,
                "Cannot connect to Oracle DB.\n\n" + e.getMessage() +
                "\n\nPlease check DBConnection settings and ensure ojdbc8.jar is on the classpath.\n" +
                "Also make sure all AMS tables are created via schema_setup.sql before starting.",
                "Connection Failed", JOptionPane.ERROR_MESSAGE);
            System.exit(1);
        }
        try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); } catch (Exception ignored) {}
        SwingUtilities.invokeLater(() -> new MainWindow().setVisible(true));
    }

    static class MainWindow extends JFrame {
        JPanel root = new JPanel(new CardLayout());
        MainWindow() {
            setTitle("Student Attendance Management System");
            setDefaultCloseOperation(EXIT_ON_CLOSE);
            setSize(1150, 720); setLocationRelativeTo(null); setContentPane(root);
            go(new HomeScreen(this));
        }
        void showHome() { go(new HomeScreen(this)); }
        void go(JPanel p) { root.removeAll(); root.add(p, "s"); ((CardLayout)root.getLayout()).show(root, "s"); revalidate(); repaint(); }
    }

    static class HomeScreen extends JPanel {
        HomeScreen(MainWindow mw) {
            setLayout(new BorderLayout()); setBackground(BG);
            JPanel hdr = new JPanel(new BorderLayout()); hdr.setBackground(PRI_D); hdr.setBorder(BorderFactory.createEmptyBorder(20, 40, 20, 40));
            JPanel ht = new JPanel(new GridLayout(2, 1, 0, 4)); ht.setOpaque(false);
            ht.add(lbl("Student Attendance Management System", Font.BOLD, 26, Color.WHITE));
            ht.add(lbl("All data entered here is saved automatically to Oracle Database", Font.PLAIN, 13, new Color(189, 215, 234)));
            hdr.add(ht, BorderLayout.CENTER); add(hdr, BorderLayout.NORTH);
            JPanel center = new JPanel(new GridBagLayout()); center.setBackground(BG); center.setBorder(BorderFactory.createEmptyBorder(40, 20, 40, 20));
            JPanel cards = new JPanel(new GridLayout(1, 3, 30, 0)); cards.setOpaque(false);
            cards.add(card("ADMIN", "Register & manage the system\nAll entries auto-save to DB", PRI, mw, true));
            cards.add(card("FACULTY", "Mark attendance & manage students\nAll entries auto-save to DB", ACC, mw, false));
            cards.add(card("STUDENT", "View your attendance\nData loaded live from DB", WRN, mw, false));
            center.add(cards); add(center, BorderLayout.CENTER);
            JPanel foot = new JPanel(); foot.setBackground(PRI_D); foot.setBorder(BorderFactory.createEmptyBorder(10, 0, 10, 0));
            foot.add(lbl("Every form submission saves directly to Oracle DB — no manual SQL needed", Font.PLAIN, 12, new Color(189, 215, 234)));
            add(foot, BorderLayout.SOUTH);
        }
        JPanel card(String role, String desc, Color c, MainWindow mw, boolean showReg) {
            JPanel p = new JPanel(new BorderLayout(0, 10)); p.setBackground(Color.WHITE); p.setPreferredSize(new Dimension(280, 280));
            p.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(220,220,220),1,true), BorderFactory.createEmptyBorder(30,25,25,25)));
            JPanel top = new JPanel(new GridLayout(2, 1, 0, 8)); top.setOpaque(false);
            top.add(lbl(role, Font.BOLD, 22, c));
            top.add(lbl("<html><center>" + desc.replace("\n", "<br>") + "</center></html>", Font.PLAIN, 12, TXL));
            JPanel bp = new JPanel(new GridLayout(showReg ? 2 : 1, 1, 0, 8)); bp.setOpaque(false);
            JButton lb = btn("Login", c);
            if ("ADMIN".equals(role))   lb.addActionListener(e -> mw.go(new AdminLogin(mw)));
            if ("FACULTY".equals(role)) lb.addActionListener(e -> mw.go(new FacultyLogin(mw)));
            if ("STUDENT".equals(role)) lb.addActionListener(e -> mw.go(new StudentLogin(mw)));
            bp.add(lb);
            if (showReg) { JButton rb = btn("Register New Admin", c.darker()); rb.addActionListener(e -> mw.go(new AdminReg(mw))); bp.add(rb); }
            p.add(top, BorderLayout.CENTER); p.add(bp, BorderLayout.SOUTH); return p;
        }
    }

    static abstract class BaseLogin extends JPanel {
        MainWindow mw; JTextField emailF = tf(); JPasswordField passF = pf(); JLabel errL = new JLabel(" ");
        BaseLogin(MainWindow mw, String role, Color c) {
            this.mw = mw; setLayout(new BorderLayout()); setBackground(BG);
            JPanel left = new JPanel(new GridBagLayout()); left.setBackground(c); left.setPreferredSize(new Dimension(320, 0));
            JPanel lc = new JPanel(new GridLayout(3, 1, 0, 10)); lc.setOpaque(false); lc.setBorder(BorderFactory.createEmptyBorder(0, 30, 0, 30));
            lc.add(new JLabel()); lc.add(lbl(role + " Portal", Font.BOLD, 26, Color.WHITE));
            lc.add(lbl(sub(), Font.PLAIN, 13, new Color(255,255,255,180))); left.add(lc); add(left, BorderLayout.WEST);
            JPanel form = new JPanel(); form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS)); form.setBackground(Color.WHITE);
            form.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(220,220,220),1,true), BorderFactory.createEmptyBorder(35,40,35,40)));
            form.setMaximumSize(new Dimension(400, 500));
            JLabel tl = title("Welcome Back"); tl.setAlignmentX(0.5f);
            JLabel sl = lbl("Sign in to your " + role.toLowerCase() + " account", Font.PLAIN, 13, TXL); sl.setAlignmentX(0.5f);
            form.add(tl); form.add(Box.createVerticalStrut(4)); form.add(sl); form.add(Box.createVerticalStrut(20));
            form.add(fl(fieldLbl())); form.add(Box.createVerticalStrut(4)); emailF.setMaximumSize(new Dimension(320, 40)); form.add(emailF); form.add(Box.createVerticalStrut(12));
            form.add(fl("Password")); form.add(Box.createVerticalStrut(4)); passF.setMaximumSize(new Dimension(320, 40)); form.add(passF); form.add(Box.createVerticalStrut(12));
            errL.setForeground(DNG); errL.setFont(new Font("Segoe UI", Font.PLAIN, 12)); errL.setAlignmentX(0.5f); form.add(errL); form.add(Box.createVerticalStrut(8));
            JButton lb = btn("Login", c); lb.setMaximumSize(new Dimension(320, 40)); lb.setAlignmentX(0.5f); lb.addActionListener(e -> login()); form.add(lb);
            if (showReg()) { form.add(Box.createVerticalStrut(8)); JButton rb = btn("Register", c.darker()); rb.setMaximumSize(new Dimension(320, 40)); rb.setAlignmentX(0.5f); rb.addActionListener(e -> reg()); form.add(rb); }
            JPanel right = new JPanel(new GridBagLayout()); right.setBackground(BG); right.add(form); add(right, BorderLayout.CENTER);
            JButton back = btn("<< Home", new Color(149,165,166)); back.addActionListener(e -> mw.showHome());
            JPanel bp = new JPanel(new FlowLayout(FlowLayout.LEFT)); bp.setBackground(BG); bp.add(back); add(bp, BorderLayout.NORTH);
        }
        abstract String sub(); abstract String fieldLbl(); abstract void login(); void reg() {} boolean showReg() { return false; }
    }

    static class AdminLogin extends BaseLogin {
        AdminLogin(MainWindow mw) { super(mw, "Admin", PRI); }
        String sub() { return "Manage courses, faculty & students"; }
        String fieldLbl() { return "Email Address"; }
        boolean showReg() { return true; } void reg() { mw.go(new AdminReg(mw)); }
        void login() {
            Admin a = DB.getAdmin(emailF.getText().trim());
            if (a == null || !a.password.equals(new String(passF.getPassword()))) errL.setText("Invalid email or password.");
            else mw.go(new AdminDash(mw, a));
        }
    }

    static class AdminReg extends JPanel {
        AdminReg(MainWindow mw) {
            setLayout(new BorderLayout()); setBackground(BG);

            JButton bk = btn("<< Back", new Color(149,165,166));
            bk.addActionListener(e -> mw.go(new AdminLogin(mw)));
            JPanel topBar = new JPanel(new FlowLayout(FlowLayout.LEFT));
            topBar.setBackground(BG); topBar.add(bk);
            add(topBar, BorderLayout.NORTH);

            JTextField adminIdField  = tf();
            JTextField nameField     = tf();
            JTextField emailField    = tf();
            JTextField phoneField    = tf();
            JTextField positionField = tf();
            JPasswordField passField = pf();
            JPasswordField confField = pf();
            adminIdField.setText(gid("ADM"));
            adminIdField.setEditable(false);

            // ── Form grid  (7 rows × 2 cols = 14 components exactly) ─
            JPanel grid = new JPanel(new GridLayout(7, 2, 10, 10));
            grid.setOpaque(false);
            grid.add(fl("Admin ID"));         grid.add(adminIdField);
            grid.add(fl("Full Name *"));      grid.add(nameField);
            grid.add(fl("Email *"));          grid.add(emailField);
            grid.add(fl("Phone"));            grid.add(phoneField);
            grid.add(fl("Position"));         grid.add(positionField);
            grid.add(fl("Password *"));       grid.add(passField);
            grid.add(fl("Confirm Password *")); grid.add(confField);

            JButton regBtn    = btn("Register & Save to DB", PRI);
            JButton cancelBtn = btn("Cancel", DNG);
            JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 20, 0));
            btnRow.setOpaque(false);
            btnRow.add(regBtn);
            btnRow.add(cancelBtn);

            JPanel card = new JPanel(new BorderLayout(0, 16));
            card.setBackground(Color.WHITE);
            card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(220,220,220)),
                BorderFactory.createEmptyBorder(30, 40, 30, 40)));
            card.add(grid,   BorderLayout.CENTER);
            card.add(btnRow, BorderLayout.SOUTH);

            JLabel titleLbl = title("Register New Admin");
            titleLbl.setHorizontalAlignment(SwingConstants.CENTER);
            JLabel subLbl = lbl("All details are saved directly to Oracle Database", Font.PLAIN, 12, TXL);
            subLbl.setHorizontalAlignment(SwingConstants.CENTER);
            JPanel titlePanel = new JPanel(new GridLayout(2, 1, 0, 4));
            titlePanel.setOpaque(false);
            titlePanel.add(titleLbl); titlePanel.add(subLbl);

            JPanel wrap = new JPanel(new BorderLayout(0, 12));
            wrap.setOpaque(false);
            wrap.add(titlePanel, BorderLayout.NORTH);
            wrap.add(card,       BorderLayout.CENTER);

            JPanel center = new JPanel(new GridBagLayout());
            center.setBackground(BG);
            center.add(wrap);
            add(center, BorderLayout.CENTER);

            regBtn.addActionListener(e -> {
                System.out.println("[REG] Register button clicked");

                String adminId  = adminIdField.getText().trim();
                String fullName = nameField.getText().trim();
                String email    = emailField.getText().trim();
                String phone    = phoneField.getText().trim();
                String position = positionField.getText().trim();
                String password = new String(passField.getPassword());
                String confirm  = new String(confField.getPassword());

                System.out.println("[REG] fullName = '" + fullName + "'");
                System.out.println("[REG] email    = '" + email    + "'");
                System.out.println("[REG] password = " + (password.isEmpty() ? "EMPTY" : "SET"));
                System.out.println("[REG] confirm  = " + (confirm.isEmpty()  ? "EMPTY" : "SET"));

                if (fullName.isEmpty() || email.isEmpty() || password.isEmpty()) {
                    System.out.println("[REG] BLOCKED: required field empty");
                    err(this, "Full Name, Email and Password are required."); return;
                }
                if (!password.equals(confirm)) {
                    System.out.println("[REG] BLOCKED: passwords do not match");
                    err(this, "Passwords do not match."); return;
                }
                System.out.println("[REG] Checking DB for duplicate email...");
                if (DB.adminExists(email)) {
                    System.out.println("[REG] BLOCKED: email already exists");
                    err(this, "This email is already registered."); return;
                }
                System.out.println("[REG] All checks passed. Saving to Oracle...");
                try {
                    DB.insertAdmin(new Admin(adminId, fullName, email, phone, password, position));
                    System.out.println("[REG] SUCCESS — admin saved to Oracle DB");
                    ok(this, "Admin registered!\nID: " + adminId + "\nEmail: " + email + "\nYou can now log in.");
                    mw.go(new AdminLogin(mw));
                } catch (SQLException ex) {
                    System.out.println("[REG] SQLException: " + ex.getMessage());
                    ex.printStackTrace();
                    err(this, "DB Error: " + ex.getMessage());
                } catch (Exception ex) {
                    System.out.println("[REG] Exception: " + ex.getMessage());
                    ex.printStackTrace();
                    err(this, "Error: " + ex.getMessage());
                }
            });

            cancelBtn.addActionListener(e -> mw.go(new AdminLogin(mw)));
        }
    }

    static class AdminDash extends JPanel {
        MainWindow mw; Admin a; JPanel ca = new JPanel(new BorderLayout());
        AdminDash(MainWindow mw, Admin a) {
            this.mw = mw; this.a = a; setLayout(new BorderLayout()); setBackground(BG);
            JPanel sb = sidebar("[A] Admin Panel", PRI_D,
                new String[][]{
                    {"  Profile"},
                    {"  ── COURSES ──"},
                    {"  + Add Course"},{"  ~ Edit Course"},{"  X Delete Course"},{"  = View Courses"},
                    {"  ── FACULTY ──"},
                    {"  + Add Faculty"},{"  ~ Update Faculty"},{"  X Delete Faculty"},{"  * Search Faculty"},{"  = View Faculty"},
                    {"  ── STUDENTS ──"},
                    {"  + Add Student"},{"  ~ Update Student"},{"  X Delete Student"},{"  * Search Student"},{"  = View Students"}},
                new Runnable[]{
                    this::profile,
                    ()->{},
                    this::addCourse, this::editCourse, this::delCourse, this::viewCourses,
                    ()->{},
                    this::addFac, this::updFac, this::delFac, this::srchFac, this::viewFac,
                    ()->{},
                    this::addStu, this::updStu, this::delStu, this::srchStu, this::viewStu},
                mw::showHome);
            ca.setBackground(BG); add(sb, BorderLayout.WEST); add(ca, BorderLayout.CENTER); profile();
        }
        void show(JPanel p) { ca.removeAll(); ca.add(p, BorderLayout.CENTER); ca.revalidate(); ca.repaint(); }

        void profile() {
            JPanel p = formPanel("Admin Profile");
            JLabel note = lbl("Changes saved directly to Oracle Database", Font.ITALIC, 11, TXL);
            JPanel f = new JPanel(new GridLayout(7, 2, 10, 10)); f.setOpaque(false);
            JTextField idF = tf(), nmF = tf(), emF = tf(), phF = tf(), poF = tf(); JPasswordField pwF = pf();
            idF.setText(a.id); idF.setEditable(false);
            nmF.setText(a.name); emF.setText(a.email); phF.setText(a.phone); poF.setText(a.position); pwF.setText(a.password);
            for (Object[] row : new Object[][]{{fl("Admin ID"),idF},{fl("Name"),nmF},{fl("Email"),emF},{fl("Phone"),phF},{fl("Position"),poF},{fl("Password"),pwF}})
            { f.add((JLabel)row[0]); f.add((JTextField)row[1]); }
            JButton sv = btn("Save to DB", ACC), ch = btn("Unlock Password", WRN);
            pwF.setEditable(false);
            ch.addActionListener(e -> { pwF.setEditable(true); pwF.requestFocus(); });
            sv.addActionListener(e -> {
                a.name = nmF.getText(); a.phone = phF.getText(); a.position = poF.getText(); a.password = new String(pwF.getPassword());
                try { DB.updateAdmin(a); ok(p, "Profile saved to Oracle DB!"); }
                catch (SQLException ex) { err(p, "DB Error: " + ex.getMessage()); }
            });
            f.add(sv); f.add(ch);
            JPanel top = new JPanel(new BorderLayout()); top.setOpaque(false); top.add(note, BorderLayout.EAST);
            JPanel body = new JPanel(new BorderLayout(0, 8)); body.setOpaque(false); body.add(top, BorderLayout.NORTH); body.add(f, BorderLayout.CENTER);
            p.add(body, BorderLayout.CENTER); show(p);
        }

        void addCourse() {
            JPanel p = formPanel("Add Course");
            JLabel note = lbl("Course saved automatically to Oracle when you click Submit", Font.ITALIC, 11, TXL);
            JTextField idF = tf(), nmF = tf();
            JPanel f = new JPanel(new GridLayout(4, 2, 10, 12)); f.setOpaque(false);
            f.add(fl("Course ID (e.g. CS101)")); f.add(idF);
            f.add(fl("Course Name"));            f.add(nmF);
            JButton sv = btn("Submit — Save to DB", ACC), bk = btn("<< Back", new Color(149,165,166));
            sv.addActionListener(e -> {
                String id = idF.getText().trim().toUpperCase(), nm = nmF.getText().trim();
                if (id.isEmpty() || nm.isEmpty()) { err(p, "Both Course ID and Name are required."); return; }
                if (DB.courseExists(id)) { err(p, "Course ID '" + id + "' already exists."); return; }
                try {
                    DB.insertCourse(new Course(id, nm));
                    ok(p, "Course '" + nm + "' saved to DB!\nID: " + id);
                    idF.setText(""); nmF.setText("");
                } catch (SQLException ex) { err(p, "DB Error: " + ex.getMessage()); }
            });
            bk.addActionListener(e -> profile());
            f.add(sv); f.add(bk);
            JPanel body = new JPanel(new BorderLayout(0, 8)); body.setOpaque(false);
            body.add(note, BorderLayout.NORTH); body.add(f, BorderLayout.CENTER);
            p.add(body, BorderLayout.CENTER); show(p);
        }

        void editCourse() {
            JPanel p = formPanel("Edit Course");
            JTextField findF = tf(); JButton fd = btn("Find", PRI); JPanel[] ea = {null};
            fd.addActionListener(e -> {
                String id = findF.getText().trim().toUpperCase();
                Map<String, Course> cs = courses(); Course c = cs.get(id);
                if (c == null) { err(p, "Course '" + id + "' not found."); return; }
                JTextField nmF = tf(); nmF.setText(c.name);
                JPanel ed = new JPanel(new GridLayout(3, 2, 10, 12)); ed.setOpaque(false);
                ed.add(fl("Course ID")); JTextField ciF = tf(); ciF.setText(c.id); ciF.setEditable(false); ed.add(ciF);
                ed.add(fl("New Name")); ed.add(nmF);
                JButton sv = btn("Save to DB", ACC), bk = btn("<< Back", new Color(149,165,166));
                sv.addActionListener(ev -> {
                    String nm = nmF.getText().trim();
                    if (nm.isEmpty()) { err(p, "Name cannot be empty."); return; }
                    c.name = nm;
                    try { DB.updateCourse(c); ok(p, "Course updated in DB!"); }
                    catch (SQLException ex) { err(p, "DB Error: " + ex.getMessage()); }
                });
                bk.addActionListener(ev -> profile()); ed.add(sv); ed.add(bk);
                if (ea[0] != null) p.remove(ea[0]); ea[0] = ed; p.add(ed, BorderLayout.CENTER); p.revalidate(); p.repaint();
            });
            JPanel top = new JPanel(new FlowLayout()); top.setOpaque(false);
            top.add(fl("Course ID:")); top.add(findF); top.add(fd);
            p.add(top, BorderLayout.NORTH); show(p);
        }

        void delCourse() {
            JPanel p = formPanel("Delete Course");
            JTextField idF = tf(); JButton dl = btn("Delete from DB", DNG), bk = btn("<< Back", new Color(149,165,166));
            dl.addActionListener(e -> {
                String id = idF.getText().trim().toUpperCase();
                int c = JOptionPane.showConfirmDialog(p, "Delete course '" + id + "'? This also removes all related attendance records.", "Confirm Delete", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
                if (c != JOptionPane.YES_OPTION) return;
                try { DB.deleteCourse(id); ok(p, "Course deleted from DB."); idF.setText(""); }
                catch (SQLException ex) { err(p, "DB Error: " + ex.getMessage()); }
            });
            bk.addActionListener(e -> profile());
            JPanel r = new JPanel(new FlowLayout()); r.setOpaque(false);
            r.add(fl("Course ID:")); r.add(idF); r.add(dl); r.add(bk);
            p.add(r, BorderLayout.CENTER); show(p);
        }

        void viewCourses() {
            JPanel p = formPanel("All Courses  (loaded live from Oracle)");
            DefaultTableModel m = new DefaultTableModel(new String[]{"Course ID","Course Name"},0) { public boolean isCellEditable(int r, int c) { return false; } };
            DB.getAllCoursesList().forEach(c -> m.addRow(new Object[]{c.id, c.name}));
            JTable t = new JTable(m); styleTable(t, PRI);
            JButton bk = btn("<< Back", new Color(149,165,166)); bk.addActionListener(e -> profile());
            JButton rf = btn("Refresh", PRI); rf.addActionListener(e -> viewCourses());
            JPanel br = new JPanel(new FlowLayout(FlowLayout.LEFT)); br.setOpaque(false); br.add(bk); br.add(rf);
            p.add(new JScrollPane(t), BorderLayout.CENTER); p.add(br, BorderLayout.SOUTH); show(p);
        }

        void addFac() {
            JPanel p = formPanel("Add Faculty");
            JLabel note = lbl("All fields saved automatically to Oracle on Submit", Font.ITALIC, 11, TXL);
            JTextField idF = tf(), nmF = tf(), emF = tf(), phF = tf(), poF = tf();
            idF.setText(gid("FAC")); idF.setEditable(false); JPasswordField psF = pf();
            Map<String, JCheckBox> cb = new LinkedHashMap<>();
            JPanel cp = courseCheckboxPanel(cb, null);
            JPanel f = new JPanel(new GridLayout(8, 2, 10, 10)); f.setOpaque(false);
            for (Object[] r : new Object[][]{{fl("Faculty ID"),idF},{fl("Full Name"),nmF},{fl("Email"),emF},{fl("Phone"),phF},{fl("Position"),poF},{fl("Password"),psF},{fl("Assign Courses"),cp}})
            { f.add((JLabel)r[0]); f.add((JComponent)r[1]); }
            JButton sv = btn("Submit — Save to DB", ACC), bk = btn("<< Back", new Color(149,165,166));
            sv.addActionListener(e -> {
                String nm = nmF.getText().trim(), em = emF.getText().trim();
                if (nm.isEmpty() || em.isEmpty() || new String(psF.getPassword()).isEmpty()) { err(p, "Name, Email and Password are required."); return; }
                if (DB.facultyExists(em)) { err(p, "Email '" + em + "' is already registered."); return; }
                Faculty fac = new Faculty(idF.getText(), nm, em, phF.getText(), new String(psF.getPassword()), poF.getText());
                cb.forEach((id, x) -> { if (x.isSelected()) fac.courseIds.add(id); });
                try {
                    DB.insertFaculty(fac);
                    ok(p, "Faculty saved to Oracle DB!\nID: " + fac.id + "\nEmail: " + em);
                    addFac();
                } catch (SQLException ex) { err(p, "DB Error: " + ex.getMessage()); }
            });
            bk.addActionListener(e -> profile()); f.add(sv); f.add(bk);
            JPanel body = new JPanel(new BorderLayout(0, 8)); body.setOpaque(false);
            body.add(note, BorderLayout.NORTH); body.add(f, BorderLayout.CENTER);
            p.add(body, BorderLayout.CENTER); show(p);
        }

        void updFac() {
            JPanel p = formPanel("Update Faculty"); JTextField ef = tf(); JButton fd = btn("Find", PRI); JPanel[] ea = {null};
            fd.addActionListener(e -> {
                Faculty fac = DB.getFaculty(ef.getText().trim());
                if (fac == null) { err(p, "Faculty not found."); return; }
                JTextField nmF = tf(), phF = tf(), poF = tf(); JPasswordField psF = pf();
                nmF.setText(fac.name); phF.setText(fac.phone); poF.setText(fac.position); psF.setText(fac.password);
                Map<String, JCheckBox> cb = new LinkedHashMap<>();
                JPanel cp = courseCheckboxPanel(cb, fac.courseIds);
                JPanel ed = new JPanel(new GridLayout(6, 2, 10, 10)); ed.setOpaque(false);
                for (Object[] r : new Object[][]{{fl("Name"),nmF},{fl("Phone"),phF},{fl("Position"),poF},{fl("Password"),psF},{fl("Courses"),cp}})
                { ed.add((JLabel)r[0]); ed.add((JComponent)r[1]); }
                JButton sv = btn("Save to DB", ACC), bk = btn("<< Back", new Color(149,165,166));
                sv.addActionListener(ev -> {
                    fac.name = nmF.getText(); fac.phone = phF.getText(); fac.position = poF.getText(); fac.password = new String(psF.getPassword());
                    fac.courseIds.clear(); cb.forEach((id, x) -> { if (x.isSelected()) fac.courseIds.add(id); });
                    try { DB.updateFaculty(fac); DB.replaceFacultyCourses(fac.id, fac.courseIds); ok(p, "Faculty updated in DB!"); }
                    catch (SQLException ex) { err(p, "DB Error: " + ex.getMessage()); }
                });
                bk.addActionListener(ev -> profile()); ed.add(sv); ed.add(bk);
                if (ea[0] != null) p.remove(ea[0]); ea[0] = ed; p.add(ed, BorderLayout.CENTER); p.revalidate(); p.repaint();
            });
            JPanel top = new JPanel(new FlowLayout()); top.setOpaque(false); top.add(fl("Faculty Email:")); top.add(ef); top.add(fd); p.add(top, BorderLayout.NORTH); show(p);
        }

        void delFac() {
            JPanel p = formPanel("Delete Faculty"); JTextField ef = tf(); JButton dl = btn("Delete from DB", DNG), bk = btn("<< Back", new Color(149,165,166));
            dl.addActionListener(e -> {
                int c = JOptionPane.showConfirmDialog(p, "Delete faculty: " + ef.getText().trim() + "?", "Confirm", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
                if (c != JOptionPane.YES_OPTION) return;
                try { DB.deleteFaculty(ef.getText().trim()); ok(p, "Faculty deleted from DB."); ef.setText(""); }
                catch (SQLException ex) { err(p, "DB Error: " + ex.getMessage()); }
            });
            bk.addActionListener(e -> profile());
            JPanel r = new JPanel(new FlowLayout()); r.setOpaque(false); r.add(fl("Email:")); r.add(ef); r.add(dl); r.add(bk); p.add(r, BorderLayout.CENTER); show(p);
        }

        void srchFac() {
            JPanel p = formPanel("Search Faculty"); JTextField sf = tf(); JButton fb = btn("Search", PRI), bk = btn("<< Back", new Color(149,165,166));
            JPanel res = new JPanel(); res.setLayout(new BoxLayout(res, BoxLayout.Y_AXIS)); res.setOpaque(false);
            fb.addActionListener(e -> {
                res.removeAll();
                DB.searchFaculties(sf.getText()).forEach(f -> {
                    JLabel l = new JLabel(f.id + " | " + f.name + " | " + f.email + " | " + f.phone + " | Courses: " + courseNames(f.courseIds));
                    l.setFont(new Font("Segoe UI", Font.PLAIN, 13)); l.setBorder(BorderFactory.createEmptyBorder(4,4,4,4)); res.add(l);
                });
                if (res.getComponentCount() == 0) res.add(lbl("No results found.", Font.ITALIC, 13, TXL));
                res.revalidate(); res.repaint();
            });
            bk.addActionListener(e -> profile());
            JPanel top = new JPanel(new FlowLayout()); top.setOpaque(false); top.add(fl("Search:")); top.add(sf); top.add(fb); top.add(bk);
            p.add(top, BorderLayout.NORTH); p.add(new JScrollPane(res), BorderLayout.CENTER); show(p);
        }

        void viewFac() {
            JPanel p = formPanel("All Faculty  (live from Oracle)");
            DefaultTableModel m = new DefaultTableModel(new String[]{"ID","Name","Email","Phone","Position","Courses"},0) { public boolean isCellEditable(int r, int c) { return false; } };
            DB.getAllFaculties().forEach(f -> m.addRow(new Object[]{f.id, f.name, f.email, f.phone, f.position, courseNames(f.courseIds)}));
            JTable t = new JTable(m); styleTable(t, PRI);
            JButton bk = btn("<< Back", new Color(149,165,166)); bk.addActionListener(e -> profile());
            JButton rf = btn("Refresh", PRI); rf.addActionListener(e -> viewFac());
            JPanel br = new JPanel(new FlowLayout(FlowLayout.LEFT)); br.setOpaque(false); br.add(bk); br.add(rf);
            p.add(new JScrollPane(t), BorderLayout.CENTER); p.add(br, BorderLayout.SOUTH); show(p);
        }

        void addStu() {
            JPanel p = formPanel("Add Student");
            JLabel note = lbl("All fields saved automatically to Oracle on Submit", Font.ITALIC, 11, TXL);
            JTextField rlF = tf(), nmF = tf(), emF = tf(), phF = tf(); rlF.setText(gid("STU")); rlF.setEditable(false); JPasswordField psF = pf();
            Map<String, JCheckBox> cb = new LinkedHashMap<>();
            JPanel cp = courseCheckboxPanel(cb, null);
            JPanel f = new JPanel(new GridLayout(7, 2, 10, 10)); f.setOpaque(false);
            for (Object[] r : new Object[][]{{fl("Roll No"),rlF},{fl("Full Name"),nmF},{fl("Email"),emF},{fl("Phone"),phF},{fl("Password"),psF},{fl("Enroll in Courses"),cp}})
            { f.add((JLabel)r[0]); f.add((JComponent)r[1]); }
            JButton sv = btn("Submit — Save to DB", ACC), bk = btn("<< Back", new Color(149,165,166));
            sv.addActionListener(e -> {
                String nm = nmF.getText().trim(), em = emF.getText().trim();
                if (nm.isEmpty() || em.isEmpty() || new String(psF.getPassword()).isEmpty()) { err(p, "Name, Email and Password are required."); return; }
                Student s = new Student(rlF.getText(), nm, em, phF.getText(), new String(psF.getPassword()));
                cb.forEach((id, x) -> { if (x.isSelected()) s.enrolledCourseIds.add(id); });
                try {
                    DB.insertStudent(s);
                    ok(p, "Student saved to Oracle DB!\nRoll: " + s.rollNo + "\nEmail: " + em);
                    addStu();
                } catch (SQLException ex) { err(p, "DB Error: " + ex.getMessage()); }
            });
            bk.addActionListener(e -> profile()); f.add(sv); f.add(bk);
            JPanel body = new JPanel(new BorderLayout(0, 8)); body.setOpaque(false);
            body.add(note, BorderLayout.NORTH); body.add(f, BorderLayout.CENTER);
            p.add(body, BorderLayout.CENTER); show(p);
        }

        void updStu() {
            JPanel p = formPanel("Update Student"); JTextField rf = tf(); JButton fd = btn("Find", PRI); JPanel[] ea = {null};
            fd.addActionListener(e -> {
                Student s = DB.getStudent(rf.getText().trim());
                if (s == null) { err(p, "Student not found."); return; }
                JTextField nmF = tf(), emF = tf(), phF = tf(); JPasswordField psF = pf();
                nmF.setText(s.name); emF.setText(s.email); phF.setText(s.phone); psF.setText(s.password);
                Map<String, JCheckBox> cb = new LinkedHashMap<>();
                JPanel cp = courseCheckboxPanel(cb, s.enrolledCourseIds);
                JPanel ed = new JPanel(new GridLayout(6, 2, 10, 10)); ed.setOpaque(false);
                for (Object[] r : new Object[][]{{fl("Name"),nmF},{fl("Email"),emF},{fl("Phone"),phF},{fl("Password"),psF},{fl("Courses"),cp}})
                { ed.add((JLabel)r[0]); ed.add((JComponent)r[1]); }
                JButton sv = btn("Save to DB", ACC), bk = btn("<< Back", new Color(149,165,166));
                sv.addActionListener(ev -> {
                    s.name = nmF.getText(); s.email = emF.getText(); s.phone = phF.getText(); s.password = new String(psF.getPassword());
                    s.enrolledCourseIds.clear(); cb.forEach((id, x) -> { if (x.isSelected()) s.enrolledCourseIds.add(id); });
                    try { DB.updateStudent(s); DB.replaceStudentCourses(s.rollNo, s.enrolledCourseIds); ok(p, "Student updated in DB!"); }
                    catch (SQLException ex) { err(p, "DB Error: " + ex.getMessage()); }
                });
                bk.addActionListener(ev -> profile()); ed.add(sv); ed.add(bk);
                if (ea[0] != null) p.remove(ea[0]); ea[0] = ed; p.add(ed, BorderLayout.CENTER); p.revalidate(); p.repaint();
            });
            JPanel top = new JPanel(new FlowLayout()); top.setOpaque(false); top.add(fl("Roll No:")); top.add(rf); top.add(fd); p.add(top, BorderLayout.NORTH); show(p);
        }

        void delStu() {
            JPanel p = formPanel("Delete Student"); JTextField rf = tf(); JButton dl = btn("Delete from DB", DNG), bk = btn("<< Back", new Color(149,165,166));
            dl.addActionListener(e -> {
                int c = JOptionPane.showConfirmDialog(p, "Delete student: " + rf.getText().trim() + "?", "Confirm", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
                if (c != JOptionPane.YES_OPTION) return;
                try { DB.deleteStudent(rf.getText().trim()); ok(p, "Student deleted from DB."); rf.setText(""); }
                catch (SQLException ex) { err(p, "DB Error: " + ex.getMessage()); }
            });
            bk.addActionListener(e -> profile());
            JPanel r = new JPanel(new FlowLayout()); r.setOpaque(false); r.add(fl("Roll No:")); r.add(rf); r.add(dl); r.add(bk); p.add(r, BorderLayout.CENTER); show(p);
        }

        void srchStu() {
            JPanel p = formPanel("Search Student"); JTextField sf = tf(); JButton fb = btn("Search", PRI), bk = btn("<< Back", new Color(149,165,166));
            JPanel res = new JPanel(); res.setLayout(new BoxLayout(res, BoxLayout.Y_AXIS)); res.setOpaque(false);
            fb.addActionListener(e -> {
                res.removeAll();
                DB.searchStudents(sf.getText()).forEach(s -> {
                    JLabel l = new JLabel(s.rollNo + " | " + s.name + " | " + s.email + " | " + s.phone + " | Courses: " + courseNames(s.enrolledCourseIds));
                    l.setFont(new Font("Segoe UI", Font.PLAIN, 13)); l.setBorder(BorderFactory.createEmptyBorder(4,4,4,4)); res.add(l);
                });
                if (res.getComponentCount() == 0) res.add(lbl("No results found.", Font.ITALIC, 13, TXL));
                res.revalidate(); res.repaint();
            });
            bk.addActionListener(e -> profile());
            JPanel top = new JPanel(new FlowLayout()); top.setOpaque(false); top.add(fl("Search:")); top.add(sf); top.add(fb); top.add(bk);
            p.add(top, BorderLayout.NORTH); p.add(new JScrollPane(res), BorderLayout.CENTER); show(p);
        }

        void viewStu() {
            JPanel p = formPanel("All Students  (live from Oracle)");
            DefaultTableModel m = new DefaultTableModel(new String[]{"Roll No","Name","Email","Phone","Enrolled Courses"},0) { public boolean isCellEditable(int r, int c) { return false; } };
            DB.getAllStudents().forEach(s -> m.addRow(new Object[]{s.rollNo, s.name, s.email, s.phone, courseNames(s.enrolledCourseIds)}));
            JTable t = new JTable(m); styleTable(t, PRI);
            JButton bk = btn("<< Back", new Color(149,165,166)); bk.addActionListener(e -> profile());
            JButton rf = btn("Refresh", PRI); rf.addActionListener(e -> viewStu());
            JPanel br = new JPanel(new FlowLayout(FlowLayout.LEFT)); br.setOpaque(false); br.add(bk); br.add(rf);
            p.add(new JScrollPane(t), BorderLayout.CENTER); p.add(br, BorderLayout.SOUTH); show(p);
        }
    }

    static class FacultyLogin extends BaseLogin {
        FacultyLogin(MainWindow mw) { super(mw, "Faculty", ACC); }
        String sub() { return "Mark attendance and manage students"; }
        String fieldLbl() { return "Email Address"; }
        void login() {
            Faculty f = DB.getFaculty(emailF.getText().trim());
            if (f == null || !f.password.equals(new String(passF.getPassword()))) errL.setText("Invalid email or password.");
            else mw.go(new FacultyDash(mw, f));
        }
    }

    static class FacultyDash extends JPanel {
        MainWindow mw; Faculty f; JPanel ca = new JPanel(new BorderLayout());
        FacultyDash(MainWindow mw, Faculty f) {
            this.mw = mw; this.f = f; setLayout(new BorderLayout()); setBackground(BG);
            JPanel sb = sidebar("[F] Faculty Panel", new Color(27,94,60),
                new String[][]{{"  Profile"},{"  Mark Attendance"},{"  View Report"},{"  + Add Student"},{"  ~ Update Student"},{"  X Delete Student"},{"  * Search Student"},{"  = View Students"}},
                new Runnable[]{this::profile, this::markAtt, this::report, this::addStu, this::updStu, this::delStu, this::srchStu, this::viewStu},
                mw::showHome);
            ca.setBackground(BG); add(sb, BorderLayout.WEST); add(ca, BorderLayout.CENTER); profile();
        }
        void show(JPanel p) { ca.removeAll(); ca.add(p, BorderLayout.CENTER); ca.revalidate(); ca.repaint(); }

        void profile() {
            JPanel p = formPanel("Faculty Profile");
            JPanel grid = new JPanel(new GridLayout(7, 2, 10, 10)); grid.setOpaque(false);
            JTextField idF = tf(), nmF = tf(), emF = tf(), phF = tf(), poF = tf(), csF = tf();
            idF.setText(f.id); idF.setEditable(false); nmF.setText(f.name); emF.setText(f.email);
            phF.setText(f.phone); poF.setText(f.position); csF.setText(courseNames(f.courseIds)); csF.setEditable(false);
            for (Object[] r : new Object[][]{{fl("Faculty ID"),idF},{fl("Name"),nmF},{fl("Email"),emF},{fl("Phone"),phF},{fl("Position"),poF},{fl("My Courses"),csF}})
            { grid.add((JLabel)r[0]); grid.add((JTextField)r[1]); }
            JButton sv = btn("Save to DB", ACC);
            sv.addActionListener(e -> {
                f.name = nmF.getText(); f.phone = phF.getText(); f.position = poF.getText();
                try { DB.updateFaculty(f); ok(p, "Profile saved to Oracle DB!"); }
                catch (SQLException ex) { err(p, "DB Error: " + ex.getMessage()); }
            });
            grid.add(sv); grid.add(new JLabel()); p.add(grid, BorderLayout.CENTER); show(p);
        }

        void markAtt() {
            JPanel p = formPanel("Mark Attendance");
            if (f.courseIds.isEmpty()) { p.add(lbl("No courses assigned. Contact Admin.", Font.ITALIC, 13, DNG), BorderLayout.CENTER); show(p); return; }
            JComboBox<String> cb = new JComboBox<>(); Map<String, Course> cs = courses();
            f.courseIds.forEach(id -> { Course c = cs.get(id); if (c != null) cb.addItem(c.id + " - " + c.name); });
            JButton ld = btn("Load Students", PRI);
            JPanel top = new JPanel(new FlowLayout()); top.setOpaque(false); top.add(fl("Course:")); top.add(cb); top.add(ld); p.add(top, BorderLayout.NORTH);
            JPanel[] aa = {null};
            ld.addActionListener(e -> {
                String sel = (String)cb.getSelectedItem(); if (sel == null) return;
                String cid = sel.split(" - ")[0];
                JPanel ap = new JPanel(); ap.setLayout(new BoxLayout(ap, BoxLayout.Y_AXIS)); ap.setOpaque(false);
                Map<String, JComboBox<String>> ab = new LinkedHashMap<>();
                List<Student> enrolled = DB.getAllStudents().stream().filter(s -> s.enrolledCourseIds.contains(cid)).collect(Collectors.toList());
                if (enrolled.isEmpty()) {
                    ap.add(lbl("No students enrolled in this course.", Font.ITALIC, 13, TXL));
                } else {
                    ap.add(lbl("  Student Name                            Roll No         Attendance", Font.BOLD, 12, TXL));
                    ap.add(new JSeparator());
                    enrolled.forEach(s -> {
                        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT)); row.setOpaque(false);
                        JLabel nm = new JLabel(String.format("%-35s  Roll: %-15s", s.name, s.rollNo)); nm.setFont(new Font("Segoe UI", Font.PLAIN, 13));
                        JComboBox<String> at = new JComboBox<>(new String[]{"Present","Absent"}); at.setFont(new Font("Segoe UI", Font.BOLD, 12));
                        ab.put(s.rollNo, at); row.add(nm); row.add(at); ap.add(row);
                    });
                }
                JButton sv = btn("Submit All Attendance to DB", ACC), bk = btn("<< Back", new Color(149,165,166));
                sv.addActionListener(ev -> {
                    if (ab.isEmpty()) { err(p, "No students to mark."); return; }
                    try {
                        for (Map.Entry<String, JComboBox<String>> en : ab.entrySet())
                            DB.insertAttendance(en.getKey(), cid, en.getValue().getSelectedItem().equals("Present"));
                        ok(p, "Attendance for " + ab.size() + " student(s) saved to Oracle DB!");
                    } catch (SQLException ex) { err(p, "DB Error: " + ex.getMessage()); }
                });
                bk.addActionListener(ev -> profile());
                JPanel br = new JPanel(new FlowLayout(FlowLayout.LEFT)); br.setOpaque(false); br.add(sv); br.add(bk);
                JPanel ct = new JPanel(new BorderLayout(0, 8)); ct.setOpaque(false); ct.add(new JScrollPane(ap), BorderLayout.CENTER); ct.add(br, BorderLayout.SOUTH);
                if (aa[0] != null) p.remove(aa[0]); aa[0] = ct; p.add(ct, BorderLayout.CENTER); p.revalidate(); p.repaint();
            });
            show(p);
        }

        void report() {
            JPanel p = formPanel("Attendance Report  (data from Oracle)");
            if (f.courseIds.isEmpty()) { p.add(lbl("No courses assigned.", Font.ITALIC, 13, DNG), BorderLayout.CENTER); show(p); return; }
            JComboBox<String> cb = new JComboBox<>(); Map<String, Course> cs = courses();
            f.courseIds.forEach(id -> { Course c = cs.get(id); if (c != null) cb.addItem(c.id + " - " + c.name); });
            JButton ld = btn("Generate Report", PRI);
            JPanel top = new JPanel(new FlowLayout()); top.setOpaque(false); top.add(fl("Course:")); top.add(cb); top.add(ld); p.add(top, BorderLayout.NORTH);
            JPanel[] ra = {null};
            ld.addActionListener(e -> {
                String sel = (String)cb.getSelectedItem(); if (sel == null) return;
                String cid = sel.split(" - ")[0];
                DefaultTableModel m = new DefaultTableModel(new String[]{"Roll No","Name","Total","Present","Absent","Percentage","Status"},0) { public boolean isCellEditable(int r, int c) { return false; } };
                DB.getAllStudents().stream().filter(s -> s.enrolledCourseIds.contains(cid)).forEach(s -> {
                    List<Boolean> at = s.attendance.getOrDefault(cid, new ArrayList<>());
                    int tot = at.size(); long pre = at.stream().filter(b -> b).count(); double pct = tot == 0 ? 0 : (pre * 100.0 / tot);
                    m.addRow(new Object[]{s.rollNo, s.name, tot, pre, tot-pre, String.format("%.1f%%", pct), pct >= 75 ? "GOOD" : pct >= 50 ? "AVERAGE" : "LOW"});
                });
                JTable t = new JTable(m); styleTable(t, ACC);
                t.getColumnModel().getColumn(6).setCellRenderer(new DefaultTableCellRenderer() {
                    public Component getTableCellRendererComponent(JTable tb, Object val, boolean sl, boolean fc, int row, int col) {
                        super.getTableCellRendererComponent(tb, val, sl, fc, row, col);
                        String v = val == null ? "" : val.toString();
                        setForeground("GOOD".equals(v) ? ACC : "LOW".equals(v) ? DNG : WRN);
                        setFont(getFont().deriveFont(Font.BOLD)); return this;
                    }
                });
                JButton bk = btn("<< Back", new Color(149,165,166)); bk.addActionListener(ev -> profile());
                JPanel br = new JPanel(new FlowLayout(FlowLayout.LEFT)); br.setOpaque(false); br.add(bk);
                JPanel ct = new JPanel(new BorderLayout()); ct.setOpaque(false); ct.add(new JScrollPane(t), BorderLayout.CENTER); ct.add(br, BorderLayout.SOUTH);
                if (ra[0] != null) p.remove(ra[0]); ra[0] = ct; p.add(ct, BorderLayout.CENTER); p.revalidate(); p.repaint();
            });
            show(p);
        }

        void addStu() {
            JPanel p = formPanel("Add Student");
            JTextField rlF = tf(), nmF = tf(), emF = tf(), phF = tf(); rlF.setText(gid("STU")); rlF.setEditable(false); JPasswordField psF = pf();
            Map<String, JCheckBox> cb = new LinkedHashMap<>();
            JPanel cp = new JPanel(new FlowLayout(FlowLayout.LEFT)); cp.setOpaque(false);
            Map<String, Course> cs = courses();
            f.courseIds.forEach(id -> { Course c = cs.get(id); if (c == null) return;
                JCheckBox x = new JCheckBox(c.id + " - " + c.name); x.setOpaque(false); x.setFont(new Font("Segoe UI", Font.PLAIN, 12)); cb.put(id, x); cp.add(x); });
            JPanel grid = new JPanel(new GridLayout(7, 2, 10, 10)); grid.setOpaque(false);
            for (Object[] r : new Object[][]{{fl("Roll No"),rlF},{fl("Full Name"),nmF},{fl("Email"),emF},{fl("Phone"),phF},{fl("Password"),psF},{fl("Courses"),cp}})
            { grid.add((JLabel)r[0]); grid.add((JComponent)r[1]); }
            JButton sv = btn("Submit — Save to DB", ACC), bk = btn("<< Back", new Color(149,165,166));
            sv.addActionListener(e -> {
                String nm = nmF.getText().trim(), em = emF.getText().trim();
                if (nm.isEmpty() || em.isEmpty()) { err(p, "Name and Email are required."); return; }
                Student s = new Student(rlF.getText(), nm, em, phF.getText(), new String(psF.getPassword()));
                cb.forEach((id, x) -> { if (x.isSelected()) s.enrolledCourseIds.add(id); });
                try { DB.insertStudent(s); ok(p, "Student saved to Oracle DB!\nRoll: " + s.rollNo); addStu(); }
                catch (SQLException ex) { err(p, "DB Error: " + ex.getMessage()); }
            });
            bk.addActionListener(e -> profile()); grid.add(sv); grid.add(bk); p.add(grid, BorderLayout.CENTER); show(p);
        }

        void updStu() {
            JPanel p = formPanel("Update Student"); JTextField rf = tf(); JButton fd = btn("Find", PRI); JPanel[] ea = {null};
            fd.addActionListener(e -> {
                Student s = DB.getStudent(rf.getText().trim());
                if (s == null) { err(p, "Student not found."); return; }
                JTextField nmF = tf(), phF = tf(); JPasswordField psF = pf();
                nmF.setText(s.name); phF.setText(s.phone); psF.setText(s.password);
                JPanel ed = new JPanel(new GridLayout(4, 2, 10, 10)); ed.setOpaque(false);
                for (Object[] r : new Object[][]{{fl("Name"),nmF},{fl("Phone"),phF},{fl("Password"),psF}})
                { ed.add((JLabel)r[0]); ed.add((JTextField)r[1]); }
                JButton sv = btn("Save to DB", ACC), bk = btn("<< Back", new Color(149,165,166));
                sv.addActionListener(ev -> {
                    s.name = nmF.getText(); s.phone = phF.getText(); s.password = new String(psF.getPassword());
                    try { DB.updateStudent(s); ok(p, "Student updated in DB!"); }
                    catch (SQLException ex) { err(p, "DB Error: " + ex.getMessage()); }
                });
                bk.addActionListener(ev -> profile()); ed.add(sv); ed.add(bk);
                if (ea[0] != null) p.remove(ea[0]); ea[0] = ed; p.add(ed, BorderLayout.CENTER); p.revalidate(); p.repaint();
            });
            JPanel top = new JPanel(new FlowLayout()); top.setOpaque(false); top.add(fl("Roll No:")); top.add(rf); top.add(fd); p.add(top, BorderLayout.NORTH); show(p);
        }

        void delStu() {
            JPanel p = formPanel("Delete Student"); JTextField rf = tf(); JButton dl = btn("Delete from DB", DNG), bk = btn("<< Back", new Color(149,165,166));
            dl.addActionListener(e -> {
                int c = JOptionPane.showConfirmDialog(p, "Delete student: " + rf.getText().trim() + "?", "Confirm", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
                if (c != JOptionPane.YES_OPTION) return;
                try { DB.deleteStudent(rf.getText().trim()); ok(p, "Student deleted from DB."); rf.setText(""); }
                catch (SQLException ex) { err(p, "DB Error: " + ex.getMessage()); }
            });
            bk.addActionListener(e -> profile());
            JPanel r = new JPanel(new FlowLayout()); r.setOpaque(false); r.add(fl("Roll No:")); r.add(rf); r.add(dl); r.add(bk); p.add(r, BorderLayout.CENTER); show(p);
        }

        void srchStu() {
            JPanel p = formPanel("Search Student"); JTextField sf = tf(); JButton fb = btn("Search", PRI), bk = btn("<< Back", new Color(149,165,166));
            JPanel res = new JPanel(); res.setLayout(new BoxLayout(res, BoxLayout.Y_AXIS)); res.setOpaque(false);
            fb.addActionListener(e -> {
                res.removeAll();
                DB.searchStudents(sf.getText()).stream().filter(s -> s.enrolledCourseIds.stream().anyMatch(id -> f.courseIds.contains(id))).forEach(s -> {
                    JLabel l = new JLabel(s.rollNo + " | " + s.name + " | " + s.email + " | " + s.phone);
                    l.setFont(new Font("Segoe UI", Font.PLAIN, 13)); l.setBorder(BorderFactory.createEmptyBorder(4,4,4,4)); res.add(l);
                });
                if (res.getComponentCount() == 0) res.add(lbl("No results found.", Font.ITALIC, 13, TXL));
                res.revalidate(); res.repaint();
            });
            bk.addActionListener(e -> profile());
            JPanel top = new JPanel(new FlowLayout()); top.setOpaque(false); top.add(fl("Search:")); top.add(sf); top.add(fb); top.add(bk);
            p.add(top, BorderLayout.NORTH); p.add(new JScrollPane(res), BorderLayout.CENTER); show(p);
        }

        void viewStu() {
            JPanel p = formPanel("My Students  (live from Oracle)");
            DefaultTableModel m = new DefaultTableModel(new String[]{"Roll No","Name","Email","Phone","Courses"},0) { public boolean isCellEditable(int r, int c) { return false; } };
            DB.getAllStudents().stream().filter(s -> s.enrolledCourseIds.stream().anyMatch(id -> f.courseIds.contains(id)))
                .forEach(s -> m.addRow(new Object[]{s.rollNo, s.name, s.email, s.phone,
                    s.enrolledCourseIds.stream().filter(id -> f.courseIds.contains(id)).map(id -> { Course c = courses().get(id); return c != null ? c.name : id; }).collect(Collectors.joining(", "))}));
            JTable t = new JTable(m); styleTable(t, ACC);
            JButton bk = btn("<< Back", new Color(149,165,166)); bk.addActionListener(e -> profile());
            JButton rf = btn("Refresh", PRI); rf.addActionListener(e -> viewStu());
            JPanel br = new JPanel(new FlowLayout(FlowLayout.LEFT)); br.setOpaque(false); br.add(bk); br.add(rf);
            p.add(new JScrollPane(t), BorderLayout.CENTER); p.add(br, BorderLayout.SOUTH); show(p);
        }
    }

    static class StudentLogin extends BaseLogin {
        StudentLogin(MainWindow mw) { super(mw, "Student", WRN); }
        String sub() { return "View your live attendance from DB"; }
        String fieldLbl() { return "Roll Number"; }
        void login() {
            Student s = DB.getStudent(emailF.getText().trim());
            if (s == null || !s.password.equals(new String(passF.getPassword()))) errL.setText("Invalid Roll Number or Password.");
            else mw.go(new StudentDash(mw, s));
        }
    }

    static class StudentDash extends JPanel {
        MainWindow mw; Student s; JPanel ca = new JPanel(new BorderLayout());
        StudentDash(MainWindow mw, Student s) {
            this.mw = mw; this.s = s; setLayout(new BorderLayout()); setBackground(BG);
            JPanel sb = sidebar("[S] Student Portal", new Color(120,80,10),
                new String[][]{{"  Profile"},{"  My Attendance"}},
                new Runnable[]{this::profile, this::attendance}, mw::showHome);
            ca.setBackground(BG); add(sb, BorderLayout.WEST); add(ca, BorderLayout.CENTER); profile();
        }
        void show(JPanel p) { ca.removeAll(); ca.add(p, BorderLayout.CENTER); ca.revalidate(); ca.repaint(); }

        void profile() {
            JPanel p = formPanel("Student Profile");
            JPanel grid = new JPanel(new GridLayout(7, 2, 10, 10)); grid.setOpaque(false);
            JTextField rlF = tf(), nmF = tf(), emF = tf(), phF = tf(), rolF = tf(), csF = tf();
            rlF.setText(s.rollNo); rlF.setEditable(false); nmF.setText(s.name); emF.setText(s.email);
            phF.setText(s.phone); rolF.setText("Student"); rolF.setEditable(false);
            csF.setText(s.enrolledCourseIds.isEmpty() ? "Not enrolled in any course" : courseNames(s.enrolledCourseIds)); csF.setEditable(false);
            for (Object[] r : new Object[][]{{fl("Roll Number"),rlF},{fl("Name"),nmF},{fl("Email"),emF},{fl("Phone"),phF},{fl("Role"),rolF},{fl("Enrolled Courses"),csF}})
            { grid.add((JLabel)r[0]); grid.add((JTextField)r[1]); }
            JButton sv = btn("Save to DB", ACC), rf = btn("Refresh from DB", PRI);
            sv.addActionListener(e -> {
                s.name = nmF.getText(); s.phone = phF.getText();
                try { DB.updateStudent(s); ok(p, "Profile saved to Oracle DB!"); }
                catch (SQLException ex) { err(p, "DB Error: " + ex.getMessage()); }
            });
            rf.addActionListener(e -> { Student fresh = DB.getStudent(s.rollNo); if (fresh != null) { s = fresh; profile(); } });
            grid.add(sv); grid.add(rf); p.add(grid, BorderLayout.CENTER); show(p);
        }

        void attendance() {
            Student fresh = DB.getStudent(s.rollNo); if (fresh != null) s = fresh;
            JPanel p = formPanel("My Attendance  (live data from Oracle DB)");
            if (s.enrolledCourseIds.isEmpty()) { p.add(lbl("You are not enrolled in any course. Contact Admin.", Font.ITALIC, 13, DNG), BorderLayout.CENTER); show(p); return; }
            Map<String, Course> cs = courses();
            JPanel cards = new JPanel(new GridLayout(0, 3, 15, 15)); cards.setOpaque(false); cards.setBorder(BorderFactory.createEmptyBorder(10, 0, 10, 0));
            s.enrolledCourseIds.forEach(cid -> {
                Course c = cs.get(cid); List<Boolean> at = s.attendance.getOrDefault(cid, new ArrayList<>());
                int tot = at.size(); long pre = at.stream().filter(b -> b).count(); double pct = tot == 0 ? 0 : (pre * 100.0 / tot);
                Color cc = pct >= 75 ? ACC : pct >= 50 ? WRN : DNG;
                JPanel card = new JPanel(new GridLayout(5, 1, 0, 4)); card.setBackground(Color.WHITE);
                card.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(cc, 2, true), BorderFactory.createEmptyBorder(12,12,12,12)));
                JLabel sn = lbl(c != null ? c.name : cid, Font.BOLD, 13, TXT); sn.setHorizontalAlignment(SwingConstants.CENTER);
                JLabel pl = lbl(String.format("%.1f%%", pct), Font.BOLD, 30, cc); pl.setHorizontalAlignment(SwingConstants.CENTER);
                for (JLabel l : new JLabel[]{sn, pl, lbl("Total: "+tot, Font.PLAIN, 12, TXL), lbl("Present: "+pre, Font.PLAIN, 12, TXL), lbl("Absent: "+(tot-pre), Font.PLAIN, 12, TXL)})
                { l.setHorizontalAlignment(SwingConstants.CENTER); card.add(l); }
                cards.add(card);
            });
            DefaultTableModel m = new DefaultTableModel(new String[]{"Course ID","Course Name","Total","Present","Absent","Percentage","Status"},0) { public boolean isCellEditable(int r, int c) { return false; } };
            s.enrolledCourseIds.forEach(cid -> {
                Course c = cs.get(cid); List<Boolean> at = s.attendance.getOrDefault(cid, new ArrayList<>());
                int tot = at.size(); long pre = at.stream().filter(b -> b).count(); double pct = tot == 0 ? 0 : (pre * 100.0 / tot);
                m.addRow(new Object[]{cid, c != null ? c.name : cid, tot, pre, tot-pre, String.format("%.1f%%", pct), pct >= 75 ? "GOOD" : pct >= 50 ? "AVERAGE" : "LOW"});
            });
            JTable t = new JTable(m); styleTable(t, WRN);
            t.getColumnModel().getColumn(6).setCellRenderer(new DefaultTableCellRenderer() {
                public Component getTableCellRendererComponent(JTable tb, Object val, boolean sl, boolean fc, int row, int col) {
                    super.getTableCellRendererComponent(tb, val, sl, fc, row, col);
                    String v = val == null ? "" : val.toString();
                    setForeground("GOOD".equals(v) ? ACC : "LOW".equals(v) ? DNG : WRN);
                    setFont(getFont().deriveFont(Font.BOLD)); return this;
                }
            });
            JButton bk = btn("<< Back", new Color(149,165,166)); bk.addActionListener(e -> profile());
            JButton rf = btn("Refresh from DB", PRI); rf.addActionListener(e -> attendance());
            JPanel br = new JPanel(new FlowLayout(FlowLayout.LEFT)); br.setOpaque(false); br.add(bk); br.add(rf);
            JPanel bot = new JPanel(new BorderLayout(0, 10)); bot.setOpaque(false); bot.add(new JScrollPane(t), BorderLayout.CENTER); bot.add(br, BorderLayout.SOUTH);
            JPanel sc = new JPanel(new BorderLayout(0, 20)); sc.setOpaque(false); sc.add(cards, BorderLayout.NORTH); sc.add(bot, BorderLayout.CENTER);
            p.add(new JScrollPane(sc), BorderLayout.CENTER); show(p);
        }
    }
}