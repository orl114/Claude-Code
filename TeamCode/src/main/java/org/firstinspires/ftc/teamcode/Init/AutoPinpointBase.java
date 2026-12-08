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
import org.firstinspires.ftc.robotcore.external.navigation.UnnormalizedAngleUnit;

import java.util.List;

/**
 * Autónomo base:
 * 1. Shooter a 825 RPM durante 7 s; del segundo 2 al 6 el intake alimenta.
 * 2. Con el Pinpoint: diagonal adelante-derecha, gira 90° a la derecha, regresa a 0°,
 *    diagonal adelante-izquierda y gira 180°.
 *
 * El recorrido son COORDENADAS del Pinpoint (puntos P0..P3 abajo), medidas desde donde arranca
 * el robot (X = hacia su frente, Y = hacia su izquierda). Al terminar muestra su posición final.
 */
@Autonomous(name = "Auto Base Pinpoint", group = "Auto")
public class AutoPinpointBase extends LinearOpMode {

    // ===== Disparo =====
    private static final double SHOOT_RPM = 825.0;
    private static final double SHOOT_TIME_S = 7.0;
    private static final double INTAKE_START_S = 2.0;   // el intake entra en este segundo...
    private static final double INTAKE_TIME_S = 4.0;    // ...y alimenta durante este tiempo
    // Potencia del intake para alimentar al shooter (positivo = "agarrar", como R1 en el TeleOp).
    // Si empuja las pelotas hacia afuera en vez de hacia el shooter, cámbiala a negativo.
    private static final double INTAKE_FEED_POWER = 0.8;

    // ===== Recorrido: COORDENADAS del Pinpoint (pulgadas y grados) =====
    // El origen (0, 0) es donde arranca el robot. X = hacia su frente al arrancar,
    // Y = hacia su IZQUIERDA (a la derecha la Y es negativa). Heading: 0° = como arrancó,
    // negativo = girado a la derecha, positivo = a la izquierda.
    // Cada punto es a dónde va el robot (no cuánto avanza): para corregir, cambia el número.
    // Punto 0: un poco hacia adelante.
    private static final double P0_X = 14.0,  P0_Y = 0.0;
    // Punto 1: diagonal adelante-derecha.
    private static final double P1_X = 44.0,  P1_Y = -35.0;
    // Punto 2: adelante, recto. Aquí gira 90° a la derecha y regresa a 0°.
    private static final double P2_X = 87.0,  P2_Y = -38.0;
    private static final double TURN1_HEADING = -90.0;
    // Después del giro de 90°: avanza un poco y lento hacia donde ve, y luego retrocede al mismo lugar.
    private static final double PUSH_FORWARD_IN = 10.0;
    private static final double PUSH_MAX_POWER = 0.3;    // lento
    // Punto 3: diagonal adelante-izquierda. Aquí hace el giro final.
    private static final double P3_X = 115.0, P3_Y = -10.0;   // antes 111 / -14: le faltaba diagonal
    // Giro final de 180° (true = por la derecha, false = por la izquierda).
    private static final boolean TURN2_TO_THE_RIGHT = true;

    // ===== Control del movimiento: PID con el Pinpoint =====
    // P empuja hacia el objetivo, I quita el error que queda al final por la fricción, y
    // D frena antes de llegar usando la velocidad real que mide el Pinpoint (no se pasa).
    // KS es un empujón mínimo para que el robot no se quede atorado a unos centímetros.
    private static final double DRIVE_KP = 0.08;          // potencia por pulgada de error
    private static final double DRIVE_KI = 0.02;          // potencia por pulgada·segundo acumulada
    private static final double DRIVE_KD = 0.012;        // frenado por pulgada/segundo de velocidad
    private static final double DRIVE_KS = 0.06;
    private static final double DRIVE_MAX_POWER = 0.9;    // antes 0.6: iba muy lento
    private static final double DRIVE_I_ZONE_IN = 6.0;    // la I solo acumula ya cerca del objetivo
    private static final double DRIVE_I_MAX_POWER = 0.15;
    private static final double TURN_KP = 0.015;          // potencia por grado de error
    private static final double TURN_KI = 0.01;           // potencia por grado·segundo acumulado
    private static final double TURN_KD = 0.0015;         // frenado por grado/segundo de giro
    private static final double TURN_KS = 0.06;
    private static final double TURN_MAX_POWER = 0.7;
    private static final double TURN_I_ZONE_DEG = 15.0;
    private static final double TURN_I_MAX_POWER = 0.10;
    private static final double POS_TOLERANCE_IN = 1.0;
    private static final double HEADING_TOLERANCE_DEG = 2.0;
    private static final double SETTLE_S = 0.15;        // tiempo dentro de tolerancia para dar el paso por bueno
    private static final double STEP_TIMEOUT_S = 5.0;   // si no llega en este tiempo, sigue con el siguiente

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

    // Motores del chasis, manejados aquí mismo (no depende de Chassis.java).
    private DcMotorEx rightFront, rightRear, leftFront, leftRear;
    private GoBildaPinpointDriver pinpoint;
    private double driveMaxPower = DRIVE_MAX_POWER;   // tope de potencia del paso actual
    private DcMotorEx shooter;
    private VoltageSensor battery;

    @Override
    public void runOpMode() {
        rightFront = hardwareMap.get(DcMotorEx.class, "FR");
        rightRear = hardwareMap.get(DcMotorEx.class, "BR");
        leftFront = hardwareMap.get(DcMotorEx.class, "FL");
        leftRear = hardwareMap.get(DcMotorEx.class, "BL");
        for (DcMotorEx m : new DcMotorEx[]{rightFront, rightRear, leftFront, leftRear}) {
            m.setMode(DcMotor.RunMode.STOP_AND_RESET_ENCODER);
            m.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);
            m.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE); // frena al llegar a cada punto
        }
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

        // ===== 1. Disparo: shooter 7 s, intake del segundo 2 al 6 =====
        shootAndFeed(robot);

        // ===== 2. Recorrido con el Pinpoint =====
        if (pinpoint != null) {
            driveTo(P0_X, P0_Y, 0.0, "0. Punto 0 (un poco adelante)");
            driveTo(P1_X, P1_Y, 0.0, "1. Punto 1 (diagonal adelante-derecha)");
            driveTo(P2_X, P2_Y, 0.0, "2. Punto 2 (adelante)");
            turnInPlace(TURN1_HEADING, "3. Giro a la derecha (en su eje)");

            // Avanza un poco y lento hacia donde está viendo, y luego retrocede al mismo lugar.
            pinpoint.update();
            Pose2D here = pinpoint.getPosition();
            double hx = here.getX(DistanceUnit.INCH);
            double hy = here.getY(DistanceUnit.INCH);
            double hRad = Math.toRadians(TURN1_HEADING);
            driveMaxPower = PUSH_MAX_POWER;
            driveTo(hx + PUSH_FORWARD_IN * Math.cos(hRad), hy + PUSH_FORWARD_IN * Math.sin(hRad),
                    TURN1_HEADING, "3b. Adelante lento");
            driveTo(hx, hy, TURN1_HEADING, "3c. Retrocede");
            driveMaxPower = DRIVE_MAX_POWER;
            turnInPlace(0.0, "4. Regresa a 0° (en su eje)");
            driveTo(P3_X, P3_Y, 0.0, "5. Punto 3 (diagonal adelante-izquierda)");
            // Para que gire 180° por el lado elegido (y no por el más corto, que en 180 es al azar),
            // se apunta a 179°.
            turnInPlace(TURN2_TO_THE_RIGHT ? -179.0 : 179.0, "6. Giro final (en su eje)");
        }

        stopDrive();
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
     * todo medido desde donde arrancó, con un PID para la posición y otro para el ángulo. Se
     * mueve y gira a la vez, y termina cuando lleva SETTLE_S dentro de la tolerancia o cuando se
     * acaba STEP_TIMEOUT_S.
     */
    private void driveTo(double targetX, double targetY, double targetHeading, String label) {
        driveTo(targetX, targetY, targetHeading, label, false);
    }

    /**
     * Gira en su propio eje hasta el ángulo heading, SIN corregir posición: las llantas solo
     * giran, así el robot no avanza ni se va de lado al girar.
     */
    private void turnInPlace(double targetHeading, String label) {
        driveTo(0.0, 0.0, targetHeading, label, true);
    }

    private void driveTo(double targetX, double targetY, double targetHeading, String label,
                         boolean turnOnly) {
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

            boolean posOk = turnOnly || distErr <= POS_TOLERANCE_IN;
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

            // ----- PID de posición (en ejes de la cancha) -----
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
                // Empujón mínimo en la dirección del objetivo, para no quedarse corto.
                outX += DRIVE_KS * ex / distErr;
                outY += DRIVE_KS * ey / distErr;
            }
            double outMag = Math.hypot(outX, outY);
            if (outMag > driveMaxPower) {
                outX *= driveMaxPower / outMag;
                outY *= driveMaxPower / outMag;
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

            // Dentro de la tolerancia, sin potencia en ese eje (para que se asiente).
            if (posOk) {
                forward = 0.0;
                left = 0.0;
            }
            if (headOk) {
                turnCCW = 0.0;
            }

            drive(forward, -left, -turnCCW);

            telemetry.addData("Paso", label);
            if (turnOnly) {
                telemetry.addData("Objetivo", "girar en su eje a %.0f°", targetHeading);
                telemetry.addData("Error ángulo", "%.1f°", headingErr);
            } else {
                telemetry.addData("Objetivo X / Y / ángulo", "%.1f\" / %.1f\" / %.0f°", targetX, targetY, targetHeading);
                telemetry.addData("Error distancia / ángulo", "%.1f\" / %.1f°", distErr, headingErr);
            }
            // Potencia que recibe cada llanta: yendo recto, las 4 deben tener el mismo número
            // (las izquierdas con signo contrario).
            telemetry.addData("Potencia FL / FR", "%.2f / %.2f", leftFront.getPower(), rightFront.getPower());
            telemetry.addData("Potencia BL / BR", "%.2f / %.2f", leftRear.getPower(), rightRear.getPower());
            addPoseTelemetry();
            telemetry.update();
        }

        stopDrive();
        sleep(150); // pausa corta entre pasos para que el robot se asiente
    }

    /**
     * Mueve el chasis respecto al robot, sin zona muerta.
     * forward + = adelante, right + = de lado a la derecha, turnCW + = girar a la derecha.
     * Mismas direcciones de motores que el TeleOp (Chassis.move2). Si alguna potencia pasa de 1,
     * se reducen todas en proporción.
     */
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
