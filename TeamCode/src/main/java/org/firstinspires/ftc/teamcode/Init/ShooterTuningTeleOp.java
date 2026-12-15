package org.firstinspires.ftc.teamcode.Init;

import com.qualcomm.hardware.lynx.LynxModule;
import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;
import com.qualcomm.robotcore.hardware.DcMotor;
import com.qualcomm.robotcore.hardware.DcMotorEx;
import com.qualcomm.robotcore.hardware.VoltageSensor;
import com.qualcomm.robotcore.util.ElapsedTime;

import java.util.List;

/**
 * TeleOp SOLO para hacer el tuning del PID del shooter. Sin chasis ni torreta.
 * kV, kP y kI arrancan en 0. El control es PID + feedforward puro (sin ráfagas ni boost),
 * para ver de verdad qué hace cada número.
 *
 * Gamepad 1:
 *   dpad derecha / izquierda = RPM +25 / -25      dpad arriba / abajo = RPM +5 / -5
 *   BACK = apagar el shooter (RPM 0)
 *   LB / RB = elegir el parámetro (kV, kP, kI, kD, kS)
 *   Y / A   = subir / bajar el parámetro elegido (de un "paso")
 *   X / B   = paso ×10 / paso ÷10 (para ajustar grueso o fino)
 *   R2 = intake hacia adentro (meter pelotas), L2 = intake hacia afuera
 *
 * Orden recomendado: 1) kS, 2) kV, 3) kP, 4) kI, 5) kD (normalmente se queda en 0 o muy chico).
 */
@TeleOp(name = "Tuning Shooter PID", group = "Pruebas")
public class ShooterTuningTeleOp extends LinearOpMode {

    // ===== Shooter (mismas medidas que el TeleOp principal) =====
    private static final double ENCODER_CPR = 28.0;
    private static final double ULTRA_RATIO = 2.89;
    // Bandas: polea de 32 en el motor y de 31 en la flywheel -> RPM de la FLYWHEEL.
    private static final double MOTOR_PULLEY_TEETH = 32.0;
    private static final double FLYWHEEL_PULLEY_TEETH = 31.0;
    private static final double RPM_FILTER = 0.4;
    private static final double MAX_INTEGRAL_POWER = 0.25;
    private static final double INTAKE_POWER = 1.0;

    // ===== Parámetros a ajustar =====
    private static final String[] NAMES = {"kV", "kP", "kI", "kD", "kS"};
    private final double[] values = {0.0, 0.0, 0.0, 0.00002, 0.08};
    private final double[] steps = {0.00001, 0.0005, 0.0001, 0.00001, 0.01};
    private int selected = 0;

    private DcMotorEx shooter;

    @Override
    public void runOpMode() {
        shooter = hardwareMap.get(DcMotorEx.class, "shooter");
        shooter.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);
        shooter.setDirection(DcMotor.Direction.REVERSE);
        shooter.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.FLOAT);

        Robot robot = new Robot(hardwareMap, telemetry);
        robot.mI1.setDirection(DcMotor.Direction.FORWARD); // igual que en el TeleOp principal

        for (LynxModule hub : hardwareMap.getAll(LynxModule.class)) {
            hub.setBulkCachingMode(LynxModule.BulkCachingMode.AUTO);
        }
        VoltageSensor battery = hardwareMap.voltageSensor.iterator().next();

        telemetry.addLine("Tuning del shooter. kV, kP y kI empiezan en 0.");
        telemetry.addLine("dpad = RPM, LB/RB = parámetro, Y/A = subir/bajar, X/B = paso x10 / /10");
        telemetry.update();
        waitForStart();

        double targetRPM = 0.0;
        double rpmFiltered = getRPM();
        double lastRpm = rpmFiltered;
        double integral = 0.0;
        double power = 0.0;

        // Medición de cada caída (tiro): RPM mínima y tiempo en recuperarse.
        boolean inDrop = false;
        double dropMin = 0.0;
        double lastDropMin = Double.NaN;
        double lastRecoveryS = Double.NaN;
        ElapsedTime dropTimer = new ElapsedTime();

        boolean lastRight = false, lastLeft = false, lastUp = false, lastDown = false;
        boolean lastLB = false, lastRB = false, lastY = false, lastA = false, lastX = false, lastB = false;
        ElapsedTime pidTimer = new ElapsedTime();
        ElapsedTime telemetryTimer = new ElapsedTime();

        while (opModeIsActive()) {
            // ----- RPM objetivo -----
            if (gamepad1.dpad_right && !lastRight) targetRPM += 25.0;
            if (gamepad1.dpad_left && !lastLeft) targetRPM -= 25.0;
            if (gamepad1.dpad_up && !lastUp) targetRPM += 5.0;
            if (gamepad1.dpad_down && !lastDown) targetRPM -= 5.0;
            if (gamepad1.back) targetRPM = 0.0;
            targetRPM = Math.max(0.0, targetRPM);
            lastRight = gamepad1.dpad_right;
            lastLeft = gamepad1.dpad_left;
            lastUp = gamepad1.dpad_up;
            lastDown = gamepad1.dpad_down;

            // ----- Parámetros -----
            if (gamepad1.left_bumper && !lastLB) selected = (selected + NAMES.length - 1) % NAMES.length;
            if (gamepad1.right_bumper && !lastRB) selected = (selected + 1) % NAMES.length;
            if (gamepad1.y && !lastY) values[selected] += steps[selected];
            if (gamepad1.a && !lastA) values[selected] = Math.max(0.0, values[selected] - steps[selected]);
            if (gamepad1.x && !lastX) steps[selected] *= 10.0;
            if (gamepad1.b && !lastB) steps[selected] /= 10.0;
            lastLB = gamepad1.left_bumper;
            lastRB = gamepad1.right_bumper;
            lastY = gamepad1.y;
            lastA = gamepad1.a;
            lastX = gamepad1.x;
            lastB = gamepad1.b;

            double kV = values[0], kP = values[1], kI = values[2], kD = values[3], kS = values[4];

            // ----- PID + feedforward -----
            double dt = Math.max(pidTimer.seconds(), 1e-3);
            pidTimer.reset();
            rpmFiltered += RPM_FILTER * (getRPM() - rpmFiltered);
            double error = targetRPM - rpmFiltered;
            double derivative = -(rpmFiltered - lastRpm) / dt;
            lastRpm = rpmFiltered;

            double ff = 0.0, pTerm = 0.0, iTerm = 0.0, dTerm = 0.0;
            if (targetRPM <= 0) {
                power = 0.0;
                integral = 0.0;
            } else {
                if (kI > 0 && Math.abs(error) < 150.0) {
                    integral += error * dt;
                    double maxIntegral = MAX_INTEGRAL_POWER / kI;
                    integral = Math.max(-maxIntegral, Math.min(maxIntegral, integral));
                } else if (kI <= 0) {
                    integral = 0.0;
                }
                ff = kV * targetRPM + kS;
                pTerm = kP * error;
                iTerm = kI * integral;
                dTerm = kD * derivative;
                power = (ff + pTerm + iTerm + dTerm) * 12.0 / Math.max(battery.getVoltage(), 8.0);
                power = Math.max(0.0, Math.min(1.0, power));
            }
            shooter.setPower(power);

            // ----- Intake para probar con pelotas -----
            double intake = 0.0;
            if (gamepad1.right_trigger > 0.2) intake = INTAKE_POWER;
            else if (gamepad1.left_trigger > 0.2) intake = -INTAKE_POWER;
            robot.mI1.setPower(intake);
            robot.mI2.setPower(intake);

            // ----- Medición de caídas: baja más de 3% = tiro; termina al volver a menos de 1% -----
            if (targetRPM > 0) {
                if (!inDrop && rpmFiltered < targetRPM * 0.97) {
                    inDrop = true;
                    dropMin = rpmFiltered;
                    dropTimer.reset();
                } else if (inDrop) {
                    dropMin = Math.min(dropMin, rpmFiltered);
                    if (rpmFiltered >= targetRPM * 0.99) {
                        inDrop = false;
                        lastDropMin = dropMin;
                        lastRecoveryS = dropTimer.seconds();
                    }
                }
            } else {
                inDrop = false;
            }

            // ----- Telemetría -----
            if (telemetryTimer.milliseconds() > 100) {
                telemetryTimer.reset();
                telemetry.addData("RPM objetivo / actual", "%.0f / %.0f  (error %.0f)", targetRPM, rpmFiltered, error);
                telemetry.addData("Potencia", "%.3f  (FF %.3f + P %.3f + I %.3f + D %.3f)", power, ff, pTerm, iTerm, dTerm);
                telemetry.addData("Batería", "%.1f V", battery.getVoltage());
                telemetry.addData("Última caída", Double.isNaN(lastDropMin) ? "-"
                        : String.format("bajó a %.0f RPM (%.0f menos), se recuperó en %.2f s",
                        lastDropMin, targetRPM - lastDropMin, lastRecoveryS));
                if (inDrop) {
                    telemetry.addData("Caída en curso", "mínimo %.0f RPM, %.2f s", dropMin, dropTimer.seconds());
                }
                telemetry.addLine("--- Parámetros (LB/RB elegir, Y/A subir/bajar, X/B paso x10 / /10) ---");
                for (int i = 0; i < NAMES.length; i++) {
                    telemetry.addData((i == selected ? ">> " : "   ") + NAMES[i],
                            "%.6f   (paso %.6f)", values[i], steps[i]);
                }
                telemetry.update();
            }
        }

        shooter.setPower(0.0);
        robot.mI1.setPower(0.0);
        robot.mI2.setPower(0.0);
    }

    /** RPM de la flywheel. */
    private double getRPM() {
        double ticksPerSec = Math.abs(shooter.getVelocity());
        return (ticksPerSec / ENCODER_CPR) * 60.0 / ULTRA_RATIO
                * MOTOR_PULLEY_TEETH / FLYWHEEL_PULLEY_TEETH;
    }
}
