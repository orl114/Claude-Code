package org.firstinspires.ftc.teamcode.Init;

import com.qualcomm.hardware.gobilda.GoBildaPinpointDriver;
import com.qualcomm.hardware.lynx.LynxModule;
import com.qualcomm.robotcore.eventloop.opmode.Autonomous;
import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;
import com.qualcomm.robotcore.hardware.DcMotor;
import com.qualcomm.robotcore.hardware.DcMotorEx;
import com.qualcomm.robotcore.hardware.Servo;
import com.qualcomm.robotcore.hardware.VoltageSensor;
import com.qualcomm.robotcore.util.ElapsedTime;

import org.firstinspires.ftc.robotcore.external.navigation.AngleUnit;
import org.firstinspires.ftc.robotcore.external.navigation.DistanceUnit;
import org.firstinspires.ftc.robotcore.external.navigation.Pose2D;
import org.firstinspires.ftc.robotcore.external.navigation.UnnormalizedAngleUnit;

import java.util.List;

/**
 * Autónomo con disparo y luego diagonal:
 * 1. Abre el tope y prende el shooter (SHOOT_TICKS = 950 ticks/s, mismo PID que el TeleOp).
 * 2. Espera a que el shooter llegue a 950 ticks/s (máximo SPINUP_MAX_S).
 * 3. Al llegar, prende el intake 4 s. Luego se apagan shooter e intake.
 * 4. Se desliza 24" a la IZQUIERDA (sin girar).
 * 5. Se va en DIAGONAL (DIAGONAL_ANGLE_DEG hacia la izquierda, DIAGONAL_DISTANCE_IN de largo),
 *    medida desde donde quedó después del deslizamiento.
 * Todo el tiempo la torreta apunta sola a la Hive (TurretAimer, solo odometría) y la pose,
 * la Hive y el ángulo de la torreta se guardan en PoseStorage para que el TeleOp siga desde ahí.
 *
 * Coordenadas desde donde arranca el robot: X = hacia su frente, Y = hacia su izquierda.
 */
@Autonomous(name = "Auto Diagonal con disparo", group = "Auto")
public class A_RojoDiagonalConDisparo extends LinearOpMode {

    // ===== Disparo =====
    // Velocidad del shooter en TICKS/S del encoder (igual que targetRPM en el TeleOp).
    private static final double SHOOT_TICKS = 950.0;
    private static final double READY_TOLERANCE_TICKS = 15.0; // "llegó" = a menos de esto de SHOOT_TICKS
    private static final double SPINUP_MAX_S = 4.0;           // si no llega en este tiempo, alimenta igual
    private static final double FEED_S = 4.0;                 // intake prendido al llegar
    // Intake igual que R1 en el TeleOp DriveIntakeSlideRPinpoint: mI1 al 100%, mI2 al 75%,
    // y los dos bajan a INTAKE_RECOVERY (65%) si el shooter está más de INTAKE_THRESHOLD_RPM abajo.
    private static final double INTAKE_MI1_POWER = 1.0;
    private static final double INTAKE_MI2_POWER = 0.75;
    private static final double INTAKE_THRESHOLD_RPM = 15.0;
    private static final double INTAKE_RECOVERY = 0.65;

    // ===== Tope (mismos valores que DriveIntakeSlideRPinpoint) =====
    private static final String TOPE_NAME = "tope";
    private static final double TOPE_ABIERTO = 0.18;

    // ===== Shooter (mismo control y ganancias que el TeleOp DriveIntakeSlideRPinpoint, en ticks/s) =====
    private static final double kS = 0.00002;
    private static final double kV = 0.00051;
    private static final double kP = 0.009;
    private static final double kI = 0.000001;
    private static final double kD = 0.000155;
    private static final double MAX_INTEGRAL_POWER = 0.25;
    private static final double SHOOTER_RPM_FILTER = 0.4;

    // ===== Poleas del shooter (igual que el TeleOp) =====
    private static final double ENCODER_CPR = 28.0;
    private static final double ULTRA_RATIO = 2.89;
    // Bandas: polea de 32 dientes en el motor y de 24 en la flywheel. La flywheel gira 32/24
    // (1.33) veces lo que el motor.
    private static final double MOTOR_PULLEY_TEETH = 32.0;
    private static final double FLYWHEEL_PULLEY_TEETH = 24.0;

    // ===== Torreta: apunta sola a la Hive (TurretAimer, igual que el TeleOp) =====
    // Torreta AL FRENTE al dar INIT. El robot arranca viendo la Hive, que está ~1.60 m enfrente,
    // medido POR EL PISO del centro del robot al centro de la Hive (igual que en el TeleOp).
    // Pulgadas; X = hacia su frente, Y = hacia su izquierda.
    private static final double GOAL_X_IN = 160.0 / 2.54; // ≈ 63"
    private static final double GOAL_Y_IN = 0.0;

    // ===== Deslizamiento =====
    private static final double SLIDE_LEFT_IN = 24.0;       // positivo = a la izquierda

    // ===== Recorrido =====
    private static final double DIAGONAL_ANGLE_DEG = 16.0;   // positivo = hacia la izquierda
    private static final double DIAGONAL_DISTANCE_IN = 87.0; // largo de la diagonal (2 losetas)
    private static final double TARGET_HEADING = 0.0;        // no gira: sigue viendo al frente

    // ===== PID de movimiento (mismos valores que AutoPinpointBase) =====
    private static final double DRIVE_KP = 0.12;
    private static final double DRIVE_KI = 0.02;
    private static final double DRIVE_KD = 0.018;
    private static final double DRIVE_KS = 0.06;
    private static final double DRIVE_MAX_POWER = 1.0;
    private static final double DRIVE_I_ZONE_IN = 6.0;
    private static final double DRIVE_I_MAX_POWER = 0.15;
    private static final double TURN_KP = 0.02;
    private static final double TURN_KI = 0.01;
    private static final double TURN_KD = 0.002;
    private static final double TURN_KS = 0.06;
    private static final double TURN_MAX_POWER = 0.9;
    private static final double TURN_I_ZONE_DEG = 15.0;
    private static final double TURN_I_MAX_POWER = 0.10;
    private static final double POS_TOLERANCE_IN = 1.5;
    private static final double HEADING_TOLERANCE_DEG = 3.0;
    private static final double SETTLE_S = 0.08;
    private static final double STEP_TIMEOUT_S = 5.0;

    // ===== Pinpoint (mismas medidas que en el TeleOp) =====
    private static final double X_POD_OFFSET_MM = 139.7;
    private static final double Y_POD_OFFSET_MM = -50.0;
    private static final GoBildaPinpointDriver.GoBildaOdometryPods POD_TYPE =
            GoBildaPinpointDriver.GoBildaOdometryPods.goBILDA_SWINGARM_POD;
    private static final GoBildaPinpointDriver.EncoderDirection X_POD_DIRECTION =
            GoBildaPinpointDriver.EncoderDirection.FORWARD;
    private static final GoBildaPinpointDriver.EncoderDirection Y_POD_DIRECTION =
            GoBildaPinpointDriver.EncoderDirection.FORWARD;

    private DcMotorEx rightFront, rightRear, leftFront, leftRear;
    private GoBildaPinpointDriver pinpoint;
    private DcMotorEx shooter;
    private VoltageSensor battery;
    private Robot robot;
    private Servo tope;
    private TurretAimer aimer;

    // Estado del PID del shooter (se mantiene entre tramos del disparo).
    private double shooterIntegral = 0.0;
    private double rpmFiltered = 0.0;
    private double lastRpm = 0.0;

    @Override
    public void runOpMode() {
        rightFront = hardwareMap.get(DcMotorEx.class, "FR");
        rightRear = hardwareMap.get(DcMotorEx.class, "BR");
        leftFront = hardwareMap.get(DcMotorEx.class, "FL");
        leftRear = hardwareMap.get(DcMotorEx.class, "BL");
        for (DcMotorEx m : new DcMotorEx[]{rightFront, rightRear, leftFront, leftRear}) {
            m.setMode(DcMotor.RunMode.STOP_AND_RESET_ENCODER);
            m.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);
            m.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);
        }

        for (LynxModule hub : hardwareMap.getAll(LynxModule.class)) {
            hub.setBulkCachingMode(LynxModule.BulkCachingMode.AUTO);
        }
        battery = hardwareMap.voltageSensor.iterator().next();

        robot = new Robot(hardwareMap, telemetry); // intake (mI1 / mI2)
        // Igual que en el TeleOp: mI1 gira al revés que mI2.
        robot.mI1.setDirection(DcMotor.Direction.FORWARD);

        shooter = hardwareMap.get(DcMotorEx.class, "shooter");
        shooter.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);
        shooter.setDirection(DcMotor.Direction.REVERSE);
        shooter.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.FLOAT);

        tope = hardwareMap.tryGet(Servo.class, TOPE_NAME);
        if (tope == null) {
            telemetry.addLine("!! Servo \"" + TOPE_NAME + "\" NO ENCONTRADO: no se abrirá el tope.");
        }

        // Torreta: su cero es donde está al dar INIT (al frente).
        aimer = new TurretAimer(hardwareMap, GOAL_X_IN, GOAL_Y_IN);
        telemetry.addLine("Torreta AL FRENTE antes de START.");


        pinpoint = hardwareMap.tryGet(GoBildaPinpointDriver.class, "pinpoint");
        if (pinpoint == null) {
            List<GoBildaPinpointDriver> all = hardwareMap.getAll(GoBildaPinpointDriver.class);
            if (!all.isEmpty()) {
                pinpoint = all.get(0);
            }
        }
        if (pinpoint != null) {
            pinpoint.setOffsets(X_POD_OFFSET_MM, Y_POD_OFFSET_MM, DistanceUnit.MM);
            pinpoint.setEncoderResolution(POD_TYPE);
            pinpoint.setEncoderDirections(X_POD_DIRECTION, Y_POD_DIRECTION);
            pinpoint.resetPosAndIMU();
            telemetry.addLine("Odometría ENCONTRADA");
        } else {
            telemetry.addLine("!! Odometría NO ENCONTRADA: el autónomo no se moverá.");
        }
        double a = Math.toRadians(DIAGONAL_ANGLE_DEG);
        double targetX = DIAGONAL_DISTANCE_IN * Math.cos(a);
        double targetY = DIAGONAL_DISTANCE_IN * Math.sin(a);
        telemetry.addData("Destino X / Y", "%.1f\" / %.1f\"", targetX, targetY);
        telemetry.addData("Hive X / Y", "%.1f\" / %.1f\"", GOAL_X_IN, GOAL_Y_IN);
        telemetry.update();

        waitForStart();

        if (pinpoint == null) {
            return;
        }
        aimer.start();

        pinpoint.setPosition(new Pose2D(DistanceUnit.INCH, 0, 0, AngleUnit.DEGREES, 0));
        ElapsedTime settle = new ElapsedTime();
        while (opModeIsActive() && settle.seconds() < 0.3) {
            pinpoint.update();
            Pose2D p0 = pinpoint.getPosition();
            if (Math.abs(p0.getX(DistanceUnit.INCH)) < 0.5
                    && Math.abs(p0.getY(DistanceUnit.INCH)) < 0.5
                    && Math.abs(p0.getHeading(AngleUnit.DEGREES)) < 1.0) {
                break;
            }
        }

        // ===== 1. Abrir el tope y prender el shooter =====
        if (tope != null) {
            tope.setPosition(TOPE_ABIERTO);
        }
        rpmFiltered = getRPM();
        lastRpm = rpmFiltered;
        shooterIntegral = 0.0;

        // ===== 2. Esperar a que el shooter llegue a SHOOT_TICKS (máximo SPINUP_MAX_S) =====
        runShooterFor(SPINUP_MAX_S, false, true, "Subiendo shooter a " + (int) SHOOT_TICKS);

        // ===== 3. Al llegar: intake prendido FEED_S =====
        runShooterFor(FEED_S, true, false, "Intake ON");

        shooter.setPower(0.0);
        robot.moveIntake(0.0);

        // ===== 4. Deslizarse 24" a la izquierda =====
        driveTo(0.0, SLIDE_LEFT_IN, TARGET_HEADING, "Deslizar 24\" a la izquierda");

        // ===== 5. Diagonal (desde donde quedó tras deslizarse) =====
        driveTo(targetX, SLIDE_LEFT_IN + targetY, TARGET_HEADING, "Diagonal");

        stopDrive();
        while (opModeIsActive()) {
            pinpoint.update();
            telemetry.addLine("Autónomo terminado.");
            updateTurretAndSave();
            addPoseTelemetry();
            telemetry.update();
        }
        aimer.stop();
    }

    /**
     * Con la pose del Pinpoint (ya actualizada en esta vuelta) hace una vuelta de la torreta
     * apuntando a la Hive y guarda pose + Hive + ángulo de torreta en PoseStorage para el TeleOp.
     */
    private void updateTurretAndSave() {
        Pose2D pose = pinpoint.getPosition();
        double x = pose.getX(DistanceUnit.INCH);
        double y = pose.getY(DistanceUnit.INCH);
        double h = pose.getHeading(AngleUnit.DEGREES);
        boolean ok = !Double.isNaN(x) && !Double.isNaN(y) && !Double.isNaN(h);
        aimer.update(ok, x, y, h, pinpoint.getHeadingVelocity(UnnormalizedAngleUnit.DEGREES),
                Double.NaN, false);
        if (ok) {
            PoseStorage.save(x, y, h, GOAL_X_IN, GOAL_Y_IN, aimer.getAngle());
        }
        telemetry.addData("Torreta", "%s (%.0f° / objetivo %.0f°)", aimer.getMode(),
                aimer.getAngle(), aimer.getTarget());
        if (ok) {
            telemetry.addData("Distancia a la Hive", "%.2f m",
                    Math.hypot(GOAL_X_IN - x, GOAL_Y_IN - y) * 0.0254);
        }
    }

    /**
     * Mantiene el shooter a SHOOT_TICKS durante "seconds" segundos, con el intake prendido o
     * apagado. Si untilReady es true, termina antes en cuanto el shooter llega a SHOOT_TICKS.
     * El robot no se mueve.
     */
    private void runShooterFor(double seconds, boolean intakeOn, boolean untilReady, String label) {
        ElapsedTime timer = new ElapsedTime();
        ElapsedTime pidTimer = new ElapsedTime();
        if (!intakeOn) {
            robot.moveIntake(0.0);
        }

        while (opModeIsActive() && timer.seconds() < seconds) {
            double dt = Math.max(pidTimer.seconds(), 1e-3);
            pidTimer.reset();
            pinpoint.update();

            rpmFiltered += SHOOTER_RPM_FILTER * (getRPM() - rpmFiltered);
            double error = SHOOT_TICKS - rpmFiltered;
            if (untilReady && rpmFiltered >= SHOOT_TICKS - READY_TOLERANCE_TICKS) {
                break; // ya llegó: sigue con el siguiente paso
            }
            double derivative = -(rpmFiltered - lastRpm) / dt;
            lastRpm = rpmFiltered;

            if (Math.abs(error) < 150.0) {
                shooterIntegral += error * dt;
                double maxIntegral = MAX_INTEGRAL_POWER / kI;
                shooterIntegral = Math.max(-maxIntegral, Math.min(maxIntegral, shooterIntegral));
            }
            double power = (kV * SHOOT_TICKS + kS)
                    + kP * error + kI * shooterIntegral + kD * derivative;
            power *= 12.0 / Math.max(battery.getVoltage(), 8.0);
            shooter.setPower(Math.max(0.0, Math.min(1.0, power)));

            if (intakeOn) {
                double scale = error > INTAKE_THRESHOLD_RPM ? INTAKE_RECOVERY : 1.0;
                robot.mI1.setPower(INTAKE_MI1_POWER * scale);
                robot.mI2.setPower(INTAKE_MI2_POWER * scale);
            }

            telemetry.addData("Paso", "%s (%.1f / %.1f s)", label, timer.seconds(), seconds);
            telemetry.addData("Shooter objetivo / actual", "%.0f / %.0f ticks/s", SHOOT_TICKS, rpmFiltered);
            telemetry.addData("Flywheel (RPM reales)", "%.0f", flywheelRpm(rpmFiltered));
            telemetry.addData("Intake", intakeOn ? "ON" : "OFF");
            updateTurretAndSave();
            addPoseTelemetry();
            telemetry.update();
        }
    }

    private double getRPM() {
        // Igual que en el TeleOp: ticks/s del encoder, sin convertir a RPM.
        double ticksPerSec = Math.abs(shooter.getVelocity());
        /* return (ticksPerSec / ENCODER_CPR) * 60.0 / ULTRA_RATIO
         * MOTOR_PULLEY_TEETH / FLYWHEEL_PULLEY_TEETH;*/
        return ticksPerSec;
    }

    /** Solo para telemetría: pasa ticks/s del encoder a RPM de la flywheel (con las poleas 32/24). */
    private double flywheelRpm(double ticksPerSec) {
        return (ticksPerSec / ENCODER_CPR) * 60.0 / ULTRA_RATIO
                * MOTOR_PULLEY_TEETH / FLYWHEEL_PULLEY_TEETH;
    }

    /** Lleva el robot a (x, y, heading) con PID de posición y de ángulo (igual que AutoPinpointBase). */
    private void driveTo(double targetX, double targetY, double targetHeading, String label) {
        ElapsedTime stepTimer = new ElapsedTime();
        ElapsedTime settleTimer = new ElapsedTime();
        ElapsedTime loopTimer = new ElapsedTime();
        boolean settling = false;
        double integralX = 0.0, integralY = 0.0, integralH = 0.0;

        while (opModeIsActive() && stepTimer.seconds() < STEP_TIMEOUT_S) {
            double dt = Math.max(loopTimer.seconds(), 1e-3);
            loopTimer.reset();
            pinpoint.update();
            Pose2D pose = pinpoint.getPosition();
            double x = pose.getX(DistanceUnit.INCH);
            double y = pose.getY(DistanceUnit.INCH);
            double heading = pose.getHeading(AngleUnit.DEGREES);
            double velX = pinpoint.getVelX(DistanceUnit.INCH);
            double velY = pinpoint.getVelY(DistanceUnit.INCH);
            double velH = pinpoint.getHeadingVelocity(UnnormalizedAngleUnit.DEGREES);

            double ex = targetX - x;
            double ey = targetY - y;
            double distErr = Math.hypot(ex, ey);
            double headingErr = AngleUnit.normalizeDegrees(targetHeading - heading);

            boolean posOk = distErr <= POS_TOLERANCE_IN;
            boolean headOk = Math.abs(headingErr) <= HEADING_TOLERANCE_DEG;
            if (posOk && headOk) {
                if (!settling) {
                    settling = true;
                    settleTimer.reset();
                }
                if (settleTimer.seconds() >= SETTLE_S) {
                    break;
                }
            } else {
                settling = false;
            }

            // ----- PID de posición (ejes de la cancha) -----
            if (distErr < DRIVE_I_ZONE_IN) {
                integralX += ex * dt;
                integralY += ey * dt;
            } else {
                integralX = 0.0;
                integralY = 0.0;
            }
            double iMax = DRIVE_I_MAX_POWER / DRIVE_KI;
            integralX = Math.max(-iMax, Math.min(iMax, integralX));
            integralY = Math.max(-iMax, Math.min(iMax, integralY));

            double outX = DRIVE_KP * ex + DRIVE_KI * integralX - DRIVE_KD * velX;
            double outY = DRIVE_KP * ey + DRIVE_KI * integralY - DRIVE_KD * velY;
            if (!posOk) {
                outX += DRIVE_KS * ex / distErr;
                outY += DRIVE_KS * ey / distErr;
            }
            double outMag = Math.hypot(outX, outY);
            if (outMag > DRIVE_MAX_POWER) {
                outX *= DRIVE_MAX_POWER / outMag;
                outY *= DRIVE_MAX_POWER / outMag;
            }

            // De la cancha a la vista del robot.
            double h = Math.toRadians(heading);
            double forward = outX * Math.cos(h) + outY * Math.sin(h);
            double left = -outX * Math.sin(h) + outY * Math.cos(h);

            // ----- PID de ángulo -----
            if (Math.abs(headingErr) < TURN_I_ZONE_DEG) {
                integralH += headingErr * dt;
            } else {
                integralH = 0.0;
            }
            double ihMax = TURN_I_MAX_POWER / TURN_KI;
            integralH = Math.max(-ihMax, Math.min(ihMax, integralH));

            double turnCCW = TURN_KP * headingErr + TURN_KI * integralH - TURN_KD * velH;
            if (!headOk) {
                turnCCW += Math.signum(headingErr) * TURN_KS;
            }
            turnCCW = Math.max(-TURN_MAX_POWER, Math.min(TURN_MAX_POWER, turnCCW));

            if (posOk) {
                forward = 0.0;
                left = 0.0;
            }
            if (headOk) {
                turnCCW = 0.0;
            }

            drive(forward, -left, -turnCCW);

            telemetry.addData("Paso", label);
            telemetry.addData("Objetivo X / Y / ángulo", "%.1f\" / %.1f\" / %.0f°", targetX, targetY, targetHeading);
            telemetry.addData("Error distancia / ángulo", "%.1f\" / %.1f°", distErr, headingErr);
            updateTurretAndSave();
            addPoseTelemetry();
            telemetry.update();
        }

        stopDrive();
    }

    /** forward + = adelante, right + = derecha, turnCW + = girar a la derecha (igual que AutoPinpointBase). */
    private void drive(double forward, double right, double turnCW) {
        double rf = forward - right - turnCW;
        double rr = forward + right - turnCW;
        double lf = -forward - right - turnCW;
        double lr = -forward + right - turnCW;
        double max = Math.max(1.0, Math.max(Math.max(Math.abs(rf), Math.abs(rr)),
                Math.max(Math.abs(lf), Math.abs(lr))));
        rightFront.setPower(rf / max);
        rightRear.setPower(rr / max);
        leftFront.setPower(lf / max);
        leftRear.setPower(lr / max);
    }

    private void stopDrive() {
        rightFront.setPower(0.0);
        rightRear.setPower(0.0);
        leftFront.setPower(0.0);
        leftRear.setPower(0.0);
    }

    private void addPoseTelemetry() {
        Pose2D pose = pinpoint.getPosition();
        telemetry.addData("Odometría X / Y / heading", "%.1f\" / %.1f\" / %.0f°",
                pose.getX(DistanceUnit.INCH), pose.getY(DistanceUnit.INCH),
                pose.getHeading(AngleUnit.DEGREES));
    }
}
