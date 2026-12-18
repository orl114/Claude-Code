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
 * Autónomo base:
 * 1. Shooter sube a 738 RPM de flywheel (715 de motor); al llegar, el intake alimenta 4 s.
 * 2. Con el Pinpoint: directo en diagonal adelante-IZQUIERDA girando 90° a la izquierda.
 * 3. Tramo final (se repite FINAL_CYCLES veces, regresando al final de la diagonal): avanza
 *    poquito y lento hacia donde ve con el intake prendido; luego, sin girar, se va hacia el FONDO de la cancha
 *    (hacia la pelota roja) con el intake prendido; el shooter sube a 852 RPM de flywheel (825 de motor) y al llegar el
 *    intake alimenta 4 s.
 * Todo el tiempo la torreta apunta sola a la Hive, con la misma lógica que el TeleOp
 * (TurretAimer: odometría, 90° a la izquierda y 270° a la derecha).
 *
 * El recorrido son COORDENADAS del Pinpoint (puntos abajo), medidas desde donde arranca
 * el robot (X = hacia su frente, Y = hacia su izquierda). Al terminar muestra su posición final.
 */
@Autonomous(name = "Auto Base Pinpoint", group = "Auto")
public class AutoPinpointBase extends LinearOpMode {

    // ===== Disparo =====
    // Cada disparo: el shooter sube a sus RPM y, en cuanto llega, el intake alimenta INTAKE_TIME_S.
    // RPM de la FLYWHEEL (poleas 24T motor -> 32T flywheel). Equivalen a 715 y 825 RPM del motor,
    // los valores que se probaron antes de contar las poleas: RPM flywheel = RPM motor × 24 / 32.
    private static final double SHOOT_RPM = 536.0;         // disparo del inicio (= 715 de motor)
    private static final double FINAL_SHOOT_RPM = 619.0;   // después de agarrar pelotas (= 825 de motor)
    private static final double INTAKE_TIME_S = 4.0;
    private static final double RPM_READY_TOLERANCE = 18.0; // "llegó" = a menos de esto del objetivo
    private static final double SPINUP_MAX_S = 3.0;        // si no llega en este tiempo, alimenta igual
    private static final double FEED_DELAY_S = 0.5;        // espera tras llegar a las RPM antes del intake
    // Potencia extra del shooter mientras el intake mete pelotas (cada pelota frena la flywheel),
    // igual que en el TeleOp.
    private static final double INTAKE_LOAD_FF = 0.05;
    // Recuperación entre pelotas (igual que en el TeleOp):
    // - si un tiro baja las RPM más de RECOVERY_ENTER, potencia máxima hasta quedar a menos de
    //   RECOVERY_EXIT del objetivo;
    // - mientras tanto el intake se PAUSA, así la siguiente pelota sale con la flywheel recuperada.
    private static final double RECOVERY_ENTER_FRACTION = 0.03;
    private static final double RECOVERY_EXIT_FRACTION = 0.01;
    private static final double FEED_PAUSE_FRACTION = 0.04;
    private static final double FEED_RESUME_FRACTION = 0.015;
    private static final double SHOOT_MAX_S = 9.0;   // tope de tiempo por disparo, por si algo se atora
    // Cuántas veces se hace el tramo final (agarrar pelotas + avance + disparo).
    private static final int FINAL_CYCLES = 2;
    // Potencia del intake para alimentar al shooter (positivo = "agarrar", como R1 en el TeleOp).
    // Si empuja las pelotas hacia afuera en vez de hacia el shooter, cámbiala a negativo.
    private static final double INTAKE_FEED_POWER = 0.8;

    // Servos de empuje: abajo mientras no dispara y arriba mientras el intake alimenta al shooter.
    // Mismos servos y posiciones que el TeleOp (EmpujeDerecho / EmpujeIzquierdo, en espejo).
    private static final double EMPUJE_D_ABAJO = 0.0, EMPUJE_D_ARRIBA = 0.55;
    private static final double EMPUJE_I_ABAJO = 1.0, EMPUJE_I_ARRIBA = 0.45;
    private Servo empujeD, empujeI;

    // ===== Recorrido: COORDENADAS del Pinpoint (pulgadas y grados) =====
    // El origen (0, 0) es donde arranca el robot. X = hacia su frente al arrancar,
    // Y = hacia su IZQUIERDA (a la derecha la Y es negativa). Heading: 0° = como arrancó,
    // negativo = girado a la derecha, positivo = a la izquierda.
    // Cada punto es a dónde va el robot (no cuánto avanza): para corregir, cambia el número.
    // Punto 1: diagonal adelante-IZQUIERDA (Y positiva), GIRANDO a la vez hasta TURN1_HEADING
    // (llega ya girado).
    private static final double P1_X = 44.0,  P1_Y = 31.0;    // antes 38 / 27: le faltaba diagonal
    private static final double TURN1_HEADING = 90.0;    // 90° a la izquierda (antes -90, a la derecha)
    // En P1 (ya girado 90°): avanza poquito y lento hacia donde ve.
    private static final double PUSH_FORWARD_IN = 12.0;   // antes 6
    private static final double PUSH_MAX_POWER = 0.3;    // lento
    // Después: sin girar, se va hacia el FONDO de la cancha (X positiva, hacia donde veía al
    // arrancar) hasta la pelota roja, con el intake prendido. 4 losetas = 96".
    private static final double BALL_RUN_IN = 96.0;
    private static final double FINAL_INTAKE_POWER = 0.8;

    // ===== Torreta: apunta sola a la Hive (misma lógica que el TeleOp, en TurretAimer) =====
    // Torreta AL FRENTE al dar INIT. Posición de la Hive respecto a donde arranca el robot
    // (pulgadas; X = hacia su frente, Y = hacia su izquierda). Igual que en el TeleOp.
    private static final double GOAL_X_IN = 70.0;
    private static final double GOAL_Y_IN = 0.0;

    // ===== Control del movimiento: PID con el Pinpoint =====
    // P empuja hacia el objetivo, I quita el error que queda al final por la fricción, y
    // D frena antes de llegar usando la velocidad real que mide el Pinpoint (no se pasa).
    // KS es un empujón mínimo para que el robot no se quede atorado a unos centímetros.
    private static final double DRIVE_KP = 0.12;          // potencia por pulgada de error (antes 0.08)
    private static final double DRIVE_KI = 0.02;          // potencia por pulgada·segundo acumulada
    private static final double DRIVE_KD = 0.018;        // frenado por pulgada/segundo de velocidad
    private static final double DRIVE_KS = 0.06;
    private static final double DRIVE_MAX_POWER = 1.0;    // potencia completa (antes 0.9)
    private static final double DRIVE_I_ZONE_IN = 6.0;    // la I solo acumula ya cerca del objetivo
    private static final double DRIVE_I_MAX_POWER = 0.15;
    private static final double TURN_KP = 0.02;          // potencia por grado de error
    private static final double TURN_KI = 0.01;           // potencia por grado·segundo acumulado
    private static final double TURN_KD = 0.002;         // frenado por grado/segundo de giro
    private static final double TURN_KS = 0.06;
    private static final double TURN_MAX_POWER = 0.9;
    private static final double TURN_I_ZONE_DEG = 15.0;
    private static final double TURN_I_MAX_POWER = 0.10;
    private static final double POS_TOLERANCE_IN = 1.5;
    private static final double HEADING_TOLERANCE_DEG = 3.0;
    private static final double SETTLE_S = 0.08;        // tiempo dentro de tolerancia para dar el paso por bueno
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
    // Bandas: polea de 24 dientes en el motor y de 32 en la flywheel. La flywheel gira 24/32
    // (0.75) de lo que gira el motor; las RPM que se miden y se piden son las de la FLYWHEEL.
    private static final double MOTOR_PULLEY_TEETH = 24.0;
    private static final double FLYWHEEL_PULLEY_TEETH = 32.0;
    private static final double kS = 0.08;
    // Ganancias reescaladas a las poleas 24/32 (antes 32/31): misma potencia para la misma
    // velocidad del motor, así el shooter se comporta igual que antes.
    private static final double kV = 0.000651;  // feedforward por RPM de flywheel (antes 0.000473)
    private static final double kP = 0.0069;    // antes 0.0050
    private static final double kI = 0.0014;    // antes 0.0010
    private static final double kD = 0.0000275; // antes 0.00002
    private static final double MAX_INTEGRAL_POWER = 0.25;
    private static final double SHOOTER_RPM_FILTER = 0.4;

    // Motores del chasis, manejados aquí mismo (no depende de Chassis.java).
    private DcMotorEx rightFront, rightRear, leftFront, leftRear;
    private GoBildaPinpointDriver pinpoint;
    private TurretAimer aimer;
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

        // Torreta: mismo sentido que en el TeleOp; su cero es donde está al dar INIT (al frente).
        aimer = new TurretAimer(hardwareMap, GOAL_X_IN, GOAL_Y_IN);
        empujeD = hardwareMap.tryGet(Servo.class, "EmpujeDerecho");
        empujeI = hardwareMap.tryGet(Servo.class, "EmpujeIzquierdo");
        setEmpuje(false);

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

        aimer.start();

        // ===== 1. Disparo: shooter a 738 RPM de flywheel; al llegar, intake 4 s =====
        shootAndFeed(robot, SHOOT_RPM);

        // ===== 2. Recorrido con el Pinpoint =====
        if (pinpoint != null) {
            // Diagonal girando al mismo tiempo: llega a P1 ya viendo 90° a la izquierda.
            driveTo(P1_X, P1_Y, TURN1_HEADING, "1. Diagonal girando 90° a la izquierda");

            for (int cycle = 1; cycle <= FINAL_CYCLES; cycle++) {
                if (cycle > 1) {
                    // Regresa a donde terminaba la diagonal.
                    driveTo(P1_X, P1_Y, TURN1_HEADING, "Ciclo " + cycle + ": regresa al final de la diagonal");
                }
                finalSegment(robot, cycle);
            }
        }

        stopDrive();
        shooter.setPower(0.0);
        robot.mI1.setPower(0.0);
        robot.mI2.setPower(0.0);

        while (opModeIsActive()) {
            aimTurret(); // sigue apuntando a la Hive hasta que acabe
            telemetry.addLine("Autónomo terminado.");
            addPoseTelemetry();
            telemetry.update();
        }
    }

    /**
     * Tramo final: avanza poquito y lento, se va hacia el fondo de la cancha (pelota roja) con el
     * intake prendido, y dispara a FINAL_SHOOT_RPM (la torreta apunta sola todo el tiempo).
     * Sale desde el final de la diagonal (P1).
     */
    private void finalSegment(Robot robot, int cycle) {
        String c = "Ciclo " + cycle + ": ";
        double hRad = Math.toRadians(TURN1_HEADING);
        double cos = Math.cos(hRad), sin = Math.sin(hRad);

        double px = P1_X + PUSH_FORWARD_IN * cos;
        double py = P1_Y + PUSH_FORWARD_IN * sin;
        // Intake prendido desde aquí: al avanzar poquito y al ir hacia la pelota roja.
        robot.mI1.setPower(FINAL_INTAKE_POWER);
        robot.mI2.setPower(FINAL_INTAKE_POWER);
        driveMaxPower = PUSH_MAX_POWER;
        driveTo(px, py, TURN1_HEADING, c + "adelante poquito y lento (intake)");
        driveMaxPower = DRIVE_MAX_POWER;

        // Hacia el fondo de la cancha (X positiva), sin girar, hasta la pelota roja.
        driveTo(px + BALL_RUN_IN, py, TURN1_HEADING, c + "hacia la pelota roja del fondo (intake)");
        robot.mI1.setPower(0.0);
        robot.mI2.setPower(0.0);
        shootAndFeed(robot, FINAL_SHOOT_RPM);
    }

    /**
     * Sube el shooter a rpm; al llegar espera FEED_DELAY_S y el intake alimenta hasta sumar
     * INTAKE_TIME_S de alimentación. Entre pelotas: potencia máxima para recuperar y el intake en
     * pausa hasta que la flywheel vuelve a sus RPM.
     */
    private void shootAndFeed(Robot robot, double rpm) {
        ElapsedTime timer = new ElapsedTime();
        double feedStart = Double.NaN; // momento en que el intake puede empezar
        double fedTime = 0.0;          // tiempo que el intake ha alimentado de verdad
        boolean recovering = false;
        boolean feedPaused = false;
        ElapsedTime pidTimer = new ElapsedTime();
        double integral = 0.0;
        double rpmFiltered = getRPM();
        double lastRpm = rpmFiltered;

        while (opModeIsActive() && fedTime < INTAKE_TIME_S && timer.seconds() < SHOOT_MAX_S) {
            aimTurret(); // la torreta sigue apuntando mientras dispara
            double dt = Math.max(pidTimer.seconds(), 1e-3);
            pidTimer.reset();

            rpmFiltered += SHOOTER_RPM_FILTER * (getRPM() - rpmFiltered);
            double error = rpm - rpmFiltered;
            double derivative = -(rpmFiltered - lastRpm) / dt;
            lastRpm = rpmFiltered;

            double t = timer.seconds();
            // Cuando el shooter llega a sus RPM (o a los SPINUP_MAX_S, si no llega), espera
            // FEED_DELAY_S y ahí puede entrar el intake.
            if (Double.isNaN(feedStart)
                    && (rpmFiltered >= rpm - RPM_READY_TOLERANCE || t >= SPINUP_MAX_S)) {
                feedStart = t + FEED_DELAY_S;
            }
            boolean started = !Double.isNaN(feedStart) && t >= feedStart;

            // Recuperación con potencia máxima tras un tiro (solo ya disparando).
            if (!started) {
                recovering = false;
            } else if (!recovering && rpmFiltered < rpm * (1.0 - RECOVERY_ENTER_FRACTION)) {
                recovering = true;
            } else if (recovering && rpmFiltered >= rpm * (1.0 - RECOVERY_EXIT_FRACTION)) {
                recovering = false;
            }
            // Pausa del intake mientras se recupera.
            if (!started) {
                feedPaused = false;
            } else if (!feedPaused && rpmFiltered < rpm * (1.0 - FEED_PAUSE_FRACTION)) {
                feedPaused = true;
            } else if (feedPaused && rpmFiltered >= rpm * (1.0 - FEED_RESUME_FRACTION)) {
                feedPaused = false;
            }
            boolean feeding = started && !feedPaused;
            if (feeding) {
                fedTime += dt;
            }

            // El integrador se congela en recuperación (evita que luego se pase).
            if (!recovering && Math.abs(error) < 110.0) {
                integral += error * dt;
                double maxIntegral = MAX_INTEGRAL_POWER / kI;
                integral = Math.max(-maxIntegral, Math.min(maxIntegral, integral));
            }
            double power;
            if (recovering) {
                power = 1.0;
            } else {
                power = (kV * rpm + kS + (started ? INTAKE_LOAD_FF : 0.0))
                        + kP * error + kI * integral + kD * derivative;
                power *= 12.0 / Math.max(battery.getVoltage(), 8.0);
            }
            shooter.setPower(Math.max(0.0, Math.min(1.0, power)));
            robot.mI1.setPower(feeding ? INTAKE_FEED_POWER : 0.0);
            robot.mI2.setPower(feeding ? INTAKE_FEED_POWER : 0.0);
            setEmpuje(started);

            telemetry.addData("Paso", "Disparando (%.1f s, alimentado %.1f de %.1f s)", t, fedTime, INTAKE_TIME_S);
            telemetry.addData("Shooter objetivo / actual", "%.0f / %.0f RPM%s", rpm, rpmFiltered,
                    recovering ? " (RECUPERANDO)" : "");
            telemetry.addData("Intake", !started ? "esperando a que llegue a las RPM"
                    : feedPaused ? "EN PAUSA (recuperando)" : "ALIMENTANDO");
            addPoseTelemetry();
            telemetry.update();
        }

        shooter.setPower(0.0);
        robot.mI1.setPower(0.0);
        robot.mI2.setPower(0.0);
        setEmpuje(false);
    }

    /** true = servos de empuje arriba (disparando), false = abajo. */
    private void setEmpuje(boolean arriba) {
        if (empujeD != null) empujeD.setPosition(arriba ? EMPUJE_D_ARRIBA : EMPUJE_D_ABAJO);
        if (empujeI != null) empujeI.setPosition(arriba ? EMPUJE_I_ARRIBA : EMPUJE_I_ABAJO);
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
            aimTurret(); // actualiza el Pinpoint y la torreta apunta a la vez que el chasis se mueve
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
        // Pausa corta entre pasos para que el robot se asiente (la torreta sigue controlada).
        ElapsedTime pause = new ElapsedTime();
        while (opModeIsActive() && pause.milliseconds() < 150) {
            aimTurret();
        }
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

    /** Lee el Pinpoint y hace una vuelta de la torreta apuntando a la Hive. */
    private void aimTurret() {
        if (pinpoint == null) {
            aimer.update(false, 0, 0, 0, 0, Double.NaN, false);
            return;
        }
        pinpoint.update();
        Pose2D pose = pinpoint.getPosition();
        double x = pose.getX(DistanceUnit.INCH);
        double y = pose.getY(DistanceUnit.INCH);
        double h = pose.getHeading(AngleUnit.DEGREES);
        boolean ok = !Double.isNaN(x) && !Double.isNaN(y) && !Double.isNaN(h);
        aimer.update(ok, x, y, h, pinpoint.getHeadingVelocity(UnnormalizedAngleUnit.DEGREES),
                Double.NaN, false);
        if (ok) {
            // Para que el TeleOp siga desde aquí (posición, Hive y torreta).
            PoseStorage.save(x, y, h, GOAL_X_IN, GOAL_Y_IN, aimer.getAngle());
        }
    }

    private void stopDrive() {
        rightFront.setPower(0.0);
        rightRear.setPower(0.0);
        leftFront.setPower(0.0);
        leftRear.setPower(0.0);
    }

    private void addPoseTelemetry() {
        telemetry.addData("Torreta", "%s (%.0f° / objetivo %.0f°)", aimer.getMode(),
                aimer.getAngle(), aimer.getTarget());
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
        return (ticksPerSec / ENCODER_CPR) * 60.0 / ULTRA_RATIO
                * MOTOR_PULLEY_TEETH / FLYWHEEL_PULLEY_TEETH;
    }
}
