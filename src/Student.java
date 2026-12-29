
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.Scanner;

public class Student {

    public static void registerStudent() {

        Scanner sc = new Scanner(System.in);

        System.out.print("Enter Student Name: ");
        String name = sc.nextLine();

        System.out.print("Enter Email: ");
        String email = sc.nextLine();

        System.out.print("Enter Password: ");
        String password = sc.nextLine();

        try {
            Connection con = DBConnection.getConnection();

            String query = "INSERT INTO students (student_name, email, password) VALUES (?, ?, ?)";

            PreparedStatement ps = con.prepareStatement(query);

            ps.setString(1, name);
            ps.setString(2, email);
            ps.setString(3, password);

            int result = ps.executeUpdate();

            if (result > 0) {
                System.out.println("Student registered successfully!");
            }

            ps.close();
            con.close();

        } catch (Exception e) {
            System.out.println("Registration failed!");
            e.printStackTrace();
        }
        sc.close();
    }
}
