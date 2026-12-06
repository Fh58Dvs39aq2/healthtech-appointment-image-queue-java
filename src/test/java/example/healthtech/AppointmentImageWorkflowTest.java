package example.healthtech;

public final class AppointmentImageWorkflowTest {
    public static void main(String[] args) {
        AppointmentImageWorkflow workflow = new AppointmentImageWorkflow("test-key");
        require("READY_FOR_REVIEW".equals(workflow.patientSafeStatus("patient-001", "portal", true)), "valid appointment should proceed");
        require("HOLD_FOR_REVIEW".equals(workflow.patientSafeStatus("patient-001", "", true)), "missing channel should hold notification");
        require("HOLD_FOR_REVIEW".equals(workflow.patientSafeStatus("", "portal", true)), "missing patient should hold notification");
        System.out.println("appointment decision test passed");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
