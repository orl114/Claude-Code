package org.firstinspires.ftc.teamcode.Init;

import com.qualcomm.hardware.gobilda.GoBildaPinpointDriver;
import com.qualcomm.hardware.lynx.LynxModule;
import com.qualcomm.robotcore.eventloop.opmode.Autonomous;
import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;
import com.qualcomm.robotcore.hardware.DcMotor;
import com.qualcomm.robotcore.hardware.DcMotorEx;
import com.qualcomm.robotcore.hardware.VoltageSensor;
import com.qualcomm.robotcore.util.ElapsedTime;

import org.firstinspires.ftc.robotcore.external.navigation.AngleUnit;
import org.firstinspires.ftc.robotcore.external.navigation.DistanceUnit;
import org.firstinspires.ftc.robotcore.external.navigation.Pose2D;

import java.util.List;

/**
 * Autónomo base:
 * 1. Shooter a 825 RPM durante 4 s; del segundo 2 al 4 el intake alimenta.
 * 2. Con el Pinpoint: diagonal adelante-derecha, gira 90° a la derecha, regresa a 0°,
 *    diagonal adelante-izquierda y gira 180°.
 *
 * Las distancias y ángulos están en las constantes de abajo: ajústalas según lo que haga en cancha.
 * Todo se mide desde donde arranca el robot (X = hacia su frente, Y = hacia su izquierda).
 */
@Autonomous(name = "Auto Base Pinpoint", group = "Auto")
public class AutoPinpointBase extends LinearOpMode {

    // ===== Disparo =====
    private static final double SHOOT_RPM = 825.0;
    private static final double SHOOT_TIME_S = 4.0;
    private static final double INTAKE_START_S = 2.0;   // el intake entra en este segundo...
    private static final double INTAKE_TIME_S = 2.0;    // ...y alimenta durante este tiempo
    // Potencia del intake para alimentar al shooter (positivo = "agarrar", como R1 en el TeleOp).
    // Si empuja las pelotas hacia afuera en vez de hacia el shooter, cámbiala a negativo.
    private static final double INTAKE_FEED_POWER = 0.8;

    // ===== Recorrido (pulgadas y grados) =====
    // Paso 1: diagonal hacia adelante y a la derecha.
    private static final double DIAG1_FORWARD_IN = 24.0;
    private static final double DIAG1_RIGHT_IN = 24.0;
    // Paso 2: giro a la derecha.
    private static final double TURN1_RIGHT_DEG = 90.0;
    // Paso 3: regresa a 0° (mirando como arrancó).
    // Paso 4: diagonal hacia adelante y a la izquierda.
    private static final double DIAG2_FORWARD_IN = 24.0;
    private static final double DIAG2_LEFT_IN = 24.0;
    // Paso 5: giro final (true = por la derecha, false = por la izquierda).
    private static final double TURN2_DEG = 180.0;
    private static final boolean TURN2_TO_THE_RIGHT = true;

    // ===== Control del movimiento =====
    private static final double DRIVE_KP = 0.05;        // potencia por pulgada de error
    private static final double DRIVE_MAX_POWER = 0.6;
    private static final double DRIVE_MIN_POWER = 0.12; // para vencer la fricción al final
    private static final double TURN_KP = 0.02;         // potencia por grado de error
    private static final double TURN_MAX_POWER = 0.5;
    private static final double TURN_MIN_POWER = 0.10;
    private static final double POS_TOLERANCE_IN = 1.0;
    private static final double HEADING_TOLERANCE_DEG = 2.0;
    private static final double SETTLE_S = 0.15;        // tiempo dentro de tolerancia para dar el paso por bueno
    private static final double STEP_TIMEOUT_S = 4.0;   // si no llega en este tiempo, sigue con el siguiente

    // ===== Pinpoint (mismas medidas que en el TeleOp) =====
    private static final double X_POD_OFFSET_MM = 139.7;
    private static final double Y_POD_OFFSET_MM = -50.0;
    private static final GoBildaPinpointDriver.GoBildaOdometryPods POD_TYPE =
            GoBildaPinpointDriver.GoBildaOdometryPods.goBILDA_SWINGARM_POD;
    private static final GoBildaPinpointDriver.EncoderDirection X_POD_DIRECTION =
            GoBildaPinpointDriver.EncoderDirection.FORWARD;
    private static final GoBildaPinpointDriver.EncoderDirection Y_POD_DIRECTION =
            GoBildaPinpointDriver.EncoderDirection.FORWARD;

    // ===== Shooter (mismo control que en el TeleOp) =====
    private static final double ENCODER_CPR = 28.0;
    private static final double ULTRA_RATIO = 2.89;
    private static final double kS = 0.08;
    private static final double kV = 0.000488;
    private static final double kP = 0.0050;
    private static final double kI = 0.0010;
    private static final double kD = 0.00002;
    private static final double MAX_INTEGRAL_POWER = 0.25;
    private static final double SHOOTER_RPM_FILTER = 0.4;

    private Chassis chassis;
    private GoBildaPinpointDriver pinpoint;
    private DcMotorEx shooter;
    private VoltageSensor battery;

    @Override
    public void runOpMode() {
        chassis = new Chassis(hardwareMap, telemetry, this);
        Robot robot = new Robot(hardwareMap, telemetry);

        List<LynxModule> hubs = hardwareMap.getAll(LynxModule.class);
        for (LynxModule hub : hubs) {
            hub.setBulkCachingMode(LynxModule.BulkCachingMode.AUTO);
        }
        battery = hardwareMap.voltageSensor.iterator().next();

        shooter = hardwareMap.get(DcMotorEx.class, "shooter");
        shooter.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);
        shooter.setDirection(DcMotor.Direction.REVERSE);
        shooter.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.FLOAT);

        // La torreta se queda quieta y frenada durante el autónomo.
        DcMotorEx turret = hardwareMap.get(DcMotorEx.class, "turret");
        turret.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);
        turret.setPower(0.0);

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
            telemetry.addLine("Odometría ENCONTRADA " + hardwareMap.getNamesOf(pinpoint));
        } else {
            telemetry.addLine("!! Odometría NO ENCONTRADA: el autónomo solo dispara, no se mueve.");
        }
        telemetry.addLine("Listo. Robot quieto en su posición de arranque.");
        telemetry.update();

        waitForStart();

        if (pinpoint != null) {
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
        }

        // ===== 1. Disparo: shooter 4 s, intake del segundo 2 al 4 =====
        shootAndFeed(robot);

        // ===== 2. Recorrido con el Pinpoint =====
        if (pinpoint != null) {
            double x1 = DIAG1_FORWARD_IN;
            double y1 = -DIAG1_RIGHT_IN;                 // derecha = Y negativa
            driveTo(x1, y1, 0.0, "1. Diagonal adelante-derecha");
            driveTo(x1, y1, -TURN1_RIGHT_DEG, "2. Giro a la derecha");   // derecha = ángulo negativo
            driveTo(x1, y1, 0.0, "3. Regresa a 0°");

            double x2 = x1 + DIAG2_FORWARD_IN;
            double y2 = y1 + DIAG2_LEFT_IN;              // izquierda = Y positiva
            driveTo(x2, y2, 0.0, "4. Diagonal adelante-izquierda");

            // Para que gire 180° por el lado elegido (y no por el más corto, que en 180 es al azar),
            // se apunta un poquito antes de 180.
            double finalHeading = TURN2_TO_THE_RIGHT ? -(TURN2_DEG - 1.0) : (TURN2_DEG - 1.0);
            driveTo(x2, y2, finalHeading, "5. Giro final");
        }

        chassis.stopChassis();
        shooter.setPower(0.0);
        robot.mI1.setPower(0.0);
        robot.mI2.setPower(0.0);

        while (opModeIsActive()) {
            if (pinpoint != null) {
                pinpoint.update();
            }
            telemetry.addLine("Autónomo terminado.");
            addPoseTelemetry();
            telemetry.update();
        }
    }

    /** Shooter a SHOOT_RPM durante SHOOT_TIME_S; el intake alimenta desde INTAKE_START_S. */
    private void shootAndFeed(Robot robot) {
        ElapsedTime timer = new ElapsedTime();
        ElapsedTime pidTimer = new ElapsedTime();
        double integral = 0.0;
        double rpmFiltered = getRPM();
        double lastRpm = rpmFiltered;

        while (opModeIsActive() && timer.seconds() < SHOOT_TIME_S) {
            double dt = Math.max(pidTimer.seconds(), 1e-3);
            pidTimer.reset();

            rpmFiltered += SHOOTER_RPM_FILTER * (getRPM() - rpmFiltered);
            double error = SHOOT_RPM - rpmFiltered;
            if (Math.abs(error) < 150.0) {
                integral += error * dt;
                double maxIntegral = MAX_INTEGRAL_POWER / kI;
                integral = Math.max(-maxIntegral, Math.min(maxIntegral, integral));
            }
            double derivative = -(rpmFiltered - lastRpm) / dt;
            lastRpm = rpmFiltered;

            double power = (kV * SHOOT_RPM + kS) + kP * error + kI * integral + kD * derivative;
            power *= 12.0 / Math.max(battery.getVoltage(), 8.0);
            shooter.setPower(Math.max(0.0, Math.min(1.0, power)));

            double t = timer.seconds();
            boolean feeding = t >= INTAKE_START_S && t < INTAKE_START_S + INTAKE_TIME_S;
            robot.mI1.setPower(feeding ? INTAKE_FEED_POWER : 0.0);
            robot.mI2.setPower(feeding ? INTAKE_FEED_POWER : 0.0);

            telemetry.addData("Paso", "Disparando (%.1f s)", t);
            telemetry.addData("Shooter objetivo / actual", "%.0f / %.0f RPM", SHOOT_RPM, rpmFiltered);
            telemetry.addData("Intake", feeding ? "ALIMENTANDO" : "parado");
            telemetry.update();
        }

        shooter.setPower(0.0);
        robot.mI1.setPower(0.0);
        robot.mI2.setPower(0.0);
    }

    /**
     * Lleva el robot a (x, y) con el ángulo heading (antihorario positivo; derecha = negativo),
     * todo medido desde donde arrancó. Se mueve y gira a la vez, y termina cuando lleva
     * SETTLE_S dentro de la tolerancia o cuando se acaba STEP_TIMEOUT_S.
     */
    private void driveTo(double targetX, double targetY, double targetHeading, String label) {
        ElapsedTime stepTimer = new ElapsedTime();
        ElapsedTime settleTimer = new ElapsedTime();
        boolean settling = false;

        while (opModeIsActive() && stepTimer.seconds() < STEP_TIMEOUT_S) {
            pinpoint.update();
            Pose2D pose = pinpoint.getPosition();
            double x = pose.getX(DistanceUnit.INCH);
            double y = pose.getY(DistanceUnit.INCH);
            double heading = pose.getHeading(AngleUnit.DEGREES);

            // Error en la cancha, pasado a la vista del robot.
            double ex = targetX - x;
            double ey = targetY - y;
            double h = Math.toRadians(heading);
            double forwardErr = ex * Math.cos(h) + ey * Math.sin(h);
            double leftErr = -ex * Math.sin(h) + ey * Math.cos(h);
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

            // Traslación: proporcional a la distancia, con tope y con un mínimo para no quedarse
            // corto por la fricción. Se reparte entre adelante y lado según la dirección del error.
            double forward = 0.0, right = 0.0;
            if (!posOk) {
                double speed = Math.max(DRIVE_MIN_POWER, Math.min(DRIVE_MAX_POWER, DRIVE_KP * distErr));
                forward = speed * forwardErr / distErr;
                right = -speed * leftErr / distErr;
            }

            // Giro: si el objetivo está a la izquierda (error positivo) hay que girar a la izquierda.
            double turnCW = 0.0;
            if (!headOk) {
                double turn = Math.max(TURN_MIN_POWER, Math.min(TURN_MAX_POWER, TURN_KP * Math.abs(headingErr)));
                turnCW = -Math.signum(headingErr) * turn;
            }

            chassis.driveRobotCentric(forward, right, turnCW);

            telemetry.addData("Paso", label);
            telemetry.addData("Objetivo X / Y / ángulo", "%.1f\" / %.1f\" / %.0f°", targetX, targetY, targetHeading);
            telemetry.addData("Error distancia / ángulo", "%.1f\" / %.1f°", distErr, headingErr);
            addPoseTelemetry();
            telemetry.update();
        }

        chassis.stopChassis();
        sleep(150); // pausa corta entre pasos para que el robot se asiente
    }

    private void addPoseTelemetry() {
        if (pinpoint == null) {
            return;
        }
        Pose2D pose = pinpoint.getPosition();
        telemetry.addData("Odometría X / Y / heading", "%.1f\" / %.1f\" / %.0f°",
                pose.getX(DistanceUnit.INCH), pose.getY(DistanceUnit.INCH),
                pose.getHeading(AngleUnit.DEGREES));
    }

    private double getRPM() {
        double ticksPerSec = Math.abs(shooter.getVelocity());
        return (ticksPerSec / ENCODER_CPR) * 60.0 / ULTRA_RATIO;
    }
}
