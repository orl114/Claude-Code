package org.firstinspires.ftc.teamcode.Init;

import com.acmerobotics.dashboard.FtcDashboard;
import com.acmerobotics.dashboard.config.Config;
import com.acmerobotics.dashboard.telemetry.MultipleTelemetry;
import com.qualcomm.hardware.gobilda.GoBildaPinpointDriver;
import com.qualcomm.hardware.lynx.LynxModule;
import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;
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
 * TeleOp principal: chasis field-centric, torreta que apunta a la Hive con la odometría
 * (goBILDA Pinpoint), shooter con PID e intake de dos motores.
 *
 * Antes de dar INIT: torreta apuntando AL FRENTE (ahí se pone su cero).
 * La torreta llega hasta 90° a la izquierda y 270° a la derecha.
 * Antes de dar START: robot en su marca del Loading Zone rojo, VIENDO la Hive.
 *
 * Gamepad 1: stick izq. = mover, stick der. = girar, A = lento,
 *            Y = servos de empuje abajo, X = servos de empuje arriba,
 *            BACK = recalibrar el frente (solo con el robot viendo hacia donde arrancó),
 *            R1 = agarrar con los dos motores, L1 = soltar con los dos,
 *            R2 = agarrar solo con mI1, L2 = soltar solo con mI1.
 * Gamepad 2: dpad derecha/izquierda = RPM +/- 25, B = apagar shooter,
 *            X = cerrar el tope, A = abrir el tope,
 *            stick der. = torreta a mano (mientras lo mueves), dpad abajo = centrar torreta,
 *            dpad arriba = activar/desactivar la torreta (desactivada se queda quieta, pero
 *            sigue sabiendo dónde está la Hive: al activarla apunta directo).
 */
@TeleOp(name = "LimelightTurretR_Pinpoint", group = "TeleOp")
@Config
public class DriveIntakeSlideRPinpoint extends LinearOpMode {

    // =====================================================================
    // CANCHA (pulgadas), respecto a donde arranca el robot
    // =====================================================================
    // Origen = centro del robot al dar START. X = hacia el frente del robot al arrancar,
    // Y = hacia su izquierda. El robot arranca viendo la Hive, que está ~1.60 m enfrente, medido
    // POR EL PISO del centro del robot al centro de la Hive.
    private static final double GOAL_X_IN = 160.0 / 2.54; // ≈ 63"
    private static final double GOAL_Y_IN = 0.0;

    // =====================================================================
    // PINPOINT
    // =====================================================================
    // Pod de adelante/atrás a 5.5" del centro hacia un lado; pod de los lados a 5 cm.
    private static final double X_POD_OFFSET_MM = 139.7;
    private static final double Y_POD_OFFSET_MM = -50.0;

    public static double Intake_threshold = 15;
    private static final GoBildaPinpointDriver.GoBildaOdometryPods POD_TYPE =
            GoBildaPinpointDriver.GoBildaOdometryPods.goBILDA_SWINGARM_POD;
    private static final GoBildaPinpointDriver.EncoderDirection X_POD_DIRECTION =
            GoBildaPinpointDriver.EncoderDirection.FORWARD;
    private static final GoBildaPinpointDriver.EncoderDirection Y_POD_DIRECTION =
            GoBildaPinpointDriver.EncoderDirection.FORWARD;

    // Ráfaga: las primeras SHOTS_SEGUIDOS pelotas salen seguidas (el intake no espera). Desde ahí,
    // mientras el error pase de Intake_threshold, el intake va a Intake_recovery (0 = se detiene)
    // hasta que la flywheel se recupera. El conteo vuelve a 0 al soltar R1/R2.
    public static double Intake_recovery = 0.0;
    public static int SHOTS_SEGUIDOS = 3;
    private int shotsInBurst = 0;
    private boolean lastDropped = false;

    // =====================================================================
    // TORRETA: la lógica (odometría + límites 90° izq. / 270° der.) está en
    // TurretAimer.java, la misma que usa el autónomo.
    // =====================================================================
    public static double MANUAL_TURRET_POWER = 0.6; // antes 0.3: con el motor de 312 RPM iba muy lento

    // =====================================================================
    // SERVOS
    // =====================================================================
    // Servos de empuje (gamepad 1): Y = abajo, X = arriba. Se mueven juntos; cada uno tiene sus
    // propias posiciones porque van montados en espejo.
    private static final String EMPUJE_DERECHO_NAME = "EmpujeDerecho";
    public static double EmpujeD_Arriba = 0.55;
    public static double EmpujeD_Abajo = 0.0;
    private static final String EMPUJE_IZQUIERDO_NAME = "EmpujeIzquierdo";
    public static double EmpujeI_Arriba = 0.45;
    public static double EmpujeI_Abajo = 1;
    // Tope (gamepad 2): X lo cierra, A lo abre.
    private static final String TOPE_NAME = "tope";
    public static double TOPE_CERRADO = 0.0;
    public static double TOPE_ABIERTO = 0.18;

    // =====================================================================
    // CHASIS
    // =====================================================================
    private static final double SHOOT_SPEED_SCALE = 0.45; // velocidad del chasis con "A" (gamepad 1)

    // =====================================================================
    // SHOOTER
    // =====================================================================
    private DcMotorEx shooter;
    // mI1/mI2 (motores del intake) viven en Robot, como robot.mI1 / robot.mI2.
    private VoltageSensor batteryVoltageSensor;

    // Tolerancia de RPM para disparo
    private static final double RPM_TOLERANCE = 25.0;

    private final double ENCODER_CPR = 28.0;
    private final double ULTRA_RATIO = 2.89;
    // Bandas: polea de 32 dientes en el motor y de 31 en la flywheel. La flywheel gira 32/31
    // veces lo que el motor, así que las RPM que se miden y se piden son las de la FLYWHEEL.
    private final double MOTOR_PULLEY_TEETH = 32.0;
    private final double FLYWHEEL_PULLEY_TEETH = 31.0;

    public static double kS = 0.00002;
    public static double kV = 0.00051;  // feedforward por RPM de flywheel (antes 0.000488 por RPM de motor)
    public static double kP = 0.009;
    public static double kI = 0.000001;
    public static double kD = 0.000155;

    // Recuperación del flywheel mientras el intake mete pelotas: si las RPM caen más de ENTER
    // (fracción del objetivo), da potencia máxima hasta volver a quedar a menos de EXIT; luego
    // retoma PID + feedforward. El objetivo NO cambia: solo se recupera hasta las RPM pedidas.
    private static final double RECOVERY_ENTER_FRACTION = 0.03;
    private static final double RECOVERY_EXIT_FRACTION = 0.01;
    private static double RECOVERY_POWER = 1.0;
    private boolean recovering = false;

    private double lastShooterPower = 0.0; // potencia aplicada al shooter (para telemetría)

    private double shooterRpmFiltered = 0.0;
    private static final double SHOOTER_RPM_FILTER = 0.4;

    private double integralSum = 0.0;
    private double maxIntegralPowerContribution = 0.25;
    private double lastRPM = 0.0; // derivada sobre la medición
    private ElapsedTime pidTimer = new ElapsedTime();
    private ElapsedTime telemetryTimer = new ElapsedTime();

    public static double targetRPM = 0.0;

    private static double INTAKE_POWER_SCALE = 1.0; // 100% (antes 0.8)

    @Override
    public void runOpMode() {
        telemetry = new MultipleTelemetry(telemetry, FtcDashboard.getInstance().getTelemetry());

        Chassis chassis = new Chassis(hardwareMap, telemetry, this);
        Robot robot = new Robot(hardwareMap, telemetry);
        // En el TeleOp, mI1 gira al revés que mI2 (mI2 se queda como en Robot.java).
        robot.mI1.setDirection(DcMotor.Direction.FORWARD);

        List<LynxModule> allHubs = hardwareMap.getAll(LynxModule.class);
        for (LynxModule module : allHubs) {
            module.setBulkCachingMode(LynxModule.BulkCachingMode.AUTO);
        }

        batteryVoltageSensor = hardwareMap.voltageSensor.iterator().next();

        shooter = hardwareMap.get(DcMotorEx.class, "shooter");
        shooter.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);
        shooter.setDirection(DcMotor.Direction.REVERSE);
        shooter.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.FLOAT);

        // Si se acaba de correr el autónomo, se sigue desde donde quedó: posición del robot,
        // posición de la Hive y ángulo de la torreta. Si no, arranque normal.
        boolean fromAuto = PoseStorage.hasFresh();
        double goalX = fromAuto ? PoseStorage.goalX : GOAL_X_IN;
        double goalY = fromAuto ? PoseStorage.goalY : GOAL_Y_IN;
        double startX = fromAuto ? PoseStorage.x : 0.0;
        double startY = fromAuto ? PoseStorage.y : 0.0;
        double startHeading = fromAuto ? PoseStorage.headingDeg : 0.0;
        TurretAimer aimer = new TurretAimer(hardwareMap, goalX, goalY,
                fromAuto ? PoseStorage.turretDeg : 0.0);
        Servo empujeD = hardwareMap.tryGet(Servo.class, EMPUJE_DERECHO_NAME);
        Servo empujeI = hardwareMap.tryGet(Servo.class, EMPUJE_IZQUIERDO_NAME);
        Servo tope = hardwareMap.tryGet(Servo.class, TOPE_NAME);

        // Pinpoint con cualquier nombre: primero "pinpoint", si no, el que esté configurado.
        GoBildaPinpointDriver pinpoint = hardwareMap.tryGet(GoBildaPinpointDriver.class, "pinpoint");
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
            telemetry.addLine("!! Odometría NO ENCONTRADA: agrega el goBILDA Pinpoint a la configuración.");
            telemetry.addLine("   Sin ella la torreta solo se mueve a mano.");
        }
        if (empujeD == null) {
            telemetry.addLine("!! Servo \"" + EMPUJE_DERECHO_NAME + "\" NO ENCONTRADO.");
        }
        if (empujeI == null) {
            telemetry.addLine("!! Servo \"" + EMPUJE_IZQUIERDO_NAME + "\" NO ENCONTRADO.");
        }
        if (tope == null) {
            telemetry.addLine("!! Servo \"" + TOPE_NAME + "\" NO ENCONTRADO: X/A del gamepad 2 no lo mueven.");
        }
        if (fromAuto) {
            telemetry.addLine("Sigue desde el AUTÓNOMO: no muevas el robot ni la torreta antes de START.");
            telemetry.addData("Posición guardada X / Y / heading", "%.1f\" / %.1f\" / %.0f°",
                    startX, startY, startHeading);
            telemetry.addData("Torreta guardada", "%.0f°", PoseStorage.turretDeg);
        } else {
            telemetry.addLine("Torreta AL FRENTE. Robot en su marca viendo la Hive. Luego START.");
        }
        telemetry.update();

        waitForStart();

        PoseStorage.consume(); // los datos del autónomo se usan una sola vez

        // Posición de arranque: (0, 0, 0°) o la que dejó el autónomo. Se espera (máx. 0.3 s) a que
        // el Pinpoint ya la reporte, para no apuntar con una posición vieja en las primeras vueltas.
        if (pinpoint != null) {
            pinpoint.setPosition(new Pose2D(DistanceUnit.INCH, startX, startY, AngleUnit.DEGREES, startHeading));
            ElapsedTime settle = new ElapsedTime();
            while (opModeIsActive() && settle.seconds() < 0.3) {
                pinpoint.update();
                Pose2D p0 = pinpoint.getPosition();
                if (Math.abs(p0.getX(DistanceUnit.INCH) - startX) < 0.5
                        && Math.abs(p0.getY(DistanceUnit.INCH) - startY) < 0.5
                        && Math.abs(AngleUnit.normalizeDegrees(p0.getHeading(AngleUnit.DEGREES) - startHeading)) < 1.0) {
                    break;
                }
            }
        }

        boolean lastDpadRight = false;
        boolean lastDpadLeft = false;

        boolean lastDpadUp = false;
        boolean turretEnabled = true;
        boolean topeAbierto = false;
        double goodX = 0.0, goodY = 0.0, goodHeading = 0.0;
        boolean poseOk = false;
        aimer.start();

        pidTimer.reset();
        telemetryTimer.reset();
        lastRPM = getRPM();
        shooterRpmFiltered = lastRPM;

        while (opModeIsActive()) {
            // =========================================================
            // 1. ODOMETRÍA
            // =========================================================
            // Al arrancar, el Pinpoint puede mandar unos instantes datos inválidos (NaN). Esos se
            // ignoran y se usa la última posición buena; la torreta no se mueve hasta tener una.
            if (pinpoint != null) {
                pinpoint.update();
                Pose2D pose = pinpoint.getPosition();
                double px = pose.getX(DistanceUnit.INCH);
                double py = pose.getY(DistanceUnit.INCH);
                double ph = pose.getHeading(AngleUnit.DEGREES);
                if (isFinite(px) && isFinite(py) && isFinite(ph)) {
                    goodX = px;
                    goodY = py;
                    goodHeading = ph;
                    poseOk = true;
                }
            }
            double odomX = goodX, odomY = goodY, headingDeg = goodHeading;
            double chassisTurnDps = pinpoint != null
                    ? pinpoint.getHeadingVelocity(UnnormalizedAngleUnit.DEGREES) : 0.0;

            // =========================================================
            // 2. TORRETA (apunta a la Hive con la odometría)
            // =========================================================
            // dpad arriba: activa/desactiva el apuntado. La odometría se sigue actualizando
            // siempre, así que al activarla apunta directo.
            boolean dpadUp = gamepad2.dpad_up;
            if (dpadUp && !lastDpadUp) {
                turretEnabled = !turretEnabled;
            }
            lastDpadUp = dpadUp;

            double manualTurret = Math.abs(gamepad2.right_stick_x) > 0.1
                    ? gamepad2.right_stick_x * MANUAL_TURRET_POWER : Double.NaN;
            if (!turretEnabled && Double.isNaN(manualTurret)) {
                manualTurret = 0.0; // desactivada: quieta (el stick la sigue moviendo a mano)
            }
            aimer.update(pinpoint != null && poseOk, odomX, odomY, headingDeg, chassisTurnDps,
                    manualTurret, gamepad2.dpad_down);

            // Servos de empuje (juntos): Y = abajo, X = arriba.
            if (gamepad1.y) {
                if (empujeD != null) empujeD.setPosition(EmpujeD_Abajo);
                if (empujeI != null) empujeI.setPosition(EmpujeI_Abajo);
            } else if (gamepad1.x) {
                if (empujeD != null) empujeD.setPosition(EmpujeD_Arriba);
                if (empujeI != null) empujeI.setPosition(EmpujeI_Arriba);
            }

            // Tope (gamepad 2): X lo cierra, A lo abre.
            if (tope != null) {
                if (gamepad2.x) {
                    tope.setPosition(TOPE_CERRADO);
                    topeAbierto = false;
                } else if (gamepad2.a) {
                    tope.setPosition(TOPE_ABIERTO);
                    topeAbierto = true;
                }
            }

            // =========================================================
            // 3. GAMEPAD 2: CONTROL DE RPM (DE 25 EN 25)
            // =========================================================
            boolean currentDpadRight = gamepad2.dpad_right;
            if (currentDpadRight && !lastDpadRight) {
                targetRPM += 25.0;
            }
            lastDpadRight = currentDpadRight;

            boolean currentDpadLeft = gamepad2.dpad_left;
            if (currentDpadLeft && !lastDpadLeft) {
                targetRPM -= 25.0;
                if (targetRPM < 0) targetRPM = 0.0;
            }
            lastDpadLeft = currentDpadLeft;

            if (gamepad2.b) { // apagar shooter (antes X; X ahora cierra el tope)
                targetRPM = 0.0;
            }

            // =========================================================
            // 4. PID DEL SHOOTER
            // =========================================================
            // RPM filtradas: la lectura del encoder del shooter trae ruido, y multiplicado por kP
            // hacía brincar la potencia sin disparar. Con el filtro se mueve en un rango angosto.
            shooterRpmFiltered += SHOOTER_RPM_FILTER * (getRPM() - shooterRpmFiltered);
            double currentRPM = shooterRpmFiltered;
            // ¿El intake está metiendo pelotas? (R1 = los dos motores, R2 = solo mI1)
            boolean intakeFeeding = targetRPM > 0
                    && (gamepad1.right_bumper || gamepad1.right_trigger > 0.2);

            double error = targetRPM - currentRPM;
            double dt = pidTimer.seconds();
            pidTimer.reset();

            double derivative = dt > 0 ? -(currentRPM - lastRPM) / dt : 0.0;
            lastRPM = currentRPM;

            if (targetRPM <= 0) {
                shooter.setPower(0.0);
                lastShooterPower = 0.0;
                integralSum = 0.0;
                recovering = false;
            } else {
                // Potencia máxima para recuperar la caída de un tiro mientras el intake mete
                // pelotas (R1/R2), solo hasta el objetivo.
                 if (!recovering && error  > 30) {
                    recovering = true;
                } else if (recovering &&  error  < 30) {
                    recovering = false;
                }

                if (!recovering && Math.abs(error) < 150.0) {
                    integralSum += error * dt;
                    double maxIntegralSum = maxIntegralPowerContribution / kI;
                    integralSum = Math.min(maxIntegralSum, Math.max(-maxIntegralSum, integralSum));
                }

                // Cuenta los tiros de la ráfaga (cada vez que el error PASA el umbral = un tiro).
                boolean dropped = error > Intake_threshold;
                if (!intakeFeeding) {
                    shotsInBurst = 0;
                } else if (dropped && !lastDropped) {
                    shotsInBurst++;
                }
                lastDropped = dropped;
                // Espera solo antes de que el shooter llegue la primera vez (aún no hay tiros)
                // o después de los primeros SHOTS_SEGUIDOS tiros.
                boolean esperar = dropped && (shotsInBurst == 0 || shotsInBurst >= SHOTS_SEGUIDOS);
                INTAKE_POWER_SCALE = esperar ? Intake_recovery : 1;

                double feedForward = (kV * targetRPM) + kS;
                double feedbackPID = (kP * error) + (kI * integralSum) + (kD * derivative);

                double rawVoltage = batteryVoltageSensor.getVoltage();
                double voltageMultiplier = 12.0 / Math.max(rawVoltage, 8.0);

                double calculatedPower = (feedForward + feedbackPID) * voltageMultiplier;
                calculatedPower = Math.min(1.0, Math.max(0.0, calculatedPower));

                // En recuperación: potencia máxima (el integrador queda congelado para evitar windup)
                lastShooterPower = recovering ? RECOVERY_POWER : calculatedPower;
                shooter.setPower(lastShooterPower);
            }

            // =========================================================
            // 5. GAMEPAD 1: CHASIS FIELD-CENTRIC (lento con "A") E INTAKE DE DOS MOTORES (AL 100%)
            // =========================================================
            double driveScale = gamepad1.a ? SHOOT_SPEED_SCALE : 1.0;
            if (gamepad1.back && pinpoint != null) {
                // Recalibra el frente: SOLO con el robot viendo hacia donde arrancó.
                pinpoint.setPosition(new Pose2D(DistanceUnit.INCH, odomX, odomY, AngleUnit.DEGREES, 0));
                headingDeg = 0.0;
            }
            double hRad = Math.toRadians(headingDeg);
            double fieldFwd = -gamepad1.left_stick_y * driveScale;  // adelante del campo
            double fieldRight = gamepad1.left_stick_x * driveScale; // derecha del campo
            double robotFwd = fieldFwd * Math.cos(hRad) - fieldRight * Math.sin(hRad);
            double robotRight = fieldFwd * Math.sin(hRad) + fieldRight * Math.cos(hRad);
            chassis.move2(-robotFwd, robotRight, gamepad1.right_stick_x * driveScale);

            // Intake:
            // - R1 (right_bumper) agarra con mI1 y mI2 juntos; L1 (left_bumper) suelta los dos juntos.
            // - R2 (right_trigger) agarra SOLO con mI1; L2 (left_trigger) suelta SOLO con mI1.
            // Los gatillos (R2/L2) mandan sobre los bumpers en mI1, por si se presionan a la vez.
            double mi1Power = 0.0;
            double mi2Power = 0.0;

            if (gamepad1.right_bumper) {
                mi1Power = 1.0 * INTAKE_POWER_SCALE;
                mi2Power = 0.75 * INTAKE_POWER_SCALE;
            } else if (gamepad1.left_bumper) {
                mi1Power = -1.0 * INTAKE_POWER_SCALE;
                mi2Power = -1.0 * INTAKE_POWER_SCALE;
            }

            if (gamepad1.right_trigger > 0.2) {
                mi1Power = 1.0 * INTAKE_POWER_SCALE;
            } else if (gamepad1.left_trigger > 0.2) {
                mi1Power = -1.0 * INTAKE_POWER_SCALE;
            }

            robot.mI1.setPower(mi1Power);
            robot.mI2.setPower(mi2Power);

            telemetry.addData("Vel", currentRPM );
            telemetry.addData("Target", targetRPM);
            telemetry.addData("error",error);
            telemetry.update();

            // =========================================================
            // 6. TELEMETRÍA CONTROLADA (Cada 100ms)
            // =========================================================
            if (telemetryTimer.milliseconds() > 100) {
                boolean rpmEnRango = targetRPM > 0 && currentRPM >= targetRPM - RPM_TOLERANCE;
                // Para armar la tabla de RPM por distancia: anota estos dos números cuando el tiro
                // entre bien. La distancia es del centro del robot a la Hive, por el piso.
                double distToHiveIn = Math.hypot(goalX - odomX, goalY - odomY);
                telemetry.addData("DISTANCIA A LA HIVE / RPM", "%.2f m  /  %.0f RPM",
                        distToHiveIn * 0.0254, targetRPM);
                telemetry.addData("Torreta (dpad arriba activa/desactiva)",
                        turretEnabled ? aimer.getMode() : "DESACTIVADA (sigue la Hive en memoria)");
                telemetry.addData("Ángulo actual / objetivo", "%.0f° / %.0f°", aimer.getAngle(), aimer.getTarget());
                telemetry.addData("Empuje derecho / izquierdo (Y abajo, X arriba)", "%s / %s",
                        empujeD != null ? String.format("%.2f", empujeD.getPosition()) : "-",
                        empujeI != null ? String.format("%.2f", empujeI.getPosition()) : "-");
                telemetry.addData("Tope (gamepad 2: X cierra, A abre)", tope == null ? "-" : (topeAbierto ? "ABIERTO" : "CERRADO"));
                telemetry.addData("Odometría X / Y / heading", "%.1f\" / %.1f\" / %.0f°",
                        odomX, odomY, headingDeg);
                telemetry.addData("Shooter Target / Actual", "%.0f / %.0f RPM", targetRPM, currentRPM);
                telemetry.addData("Intake al shooter", intakeFeeding ? "SÍ" : "no");
                telemetry.addData("Tiros en la ráfaga", "%d (seguidos hasta %d)", shotsInBurst, SHOTS_SEGUIDOS);
                telemetry.addData("Shooter listo", recovering ? "RECUPERANDO..." : (rpmEnRango ? "SÍ (RPM OK)" : "ESPERANDO..."));
                telemetry.addData("Shooter potencia / ticks/s", "%.2f / %.0f",
                        lastShooterPower, shooter.getVelocity());
                telemetry.update();
                telemetryTimer.reset();
            }
        }

        chassis.stopChassis();
        robot.mI1.setPower(0.0);
        robot.mI2.setPower(0.0);
        shooter.setPower(0.0);
        aimer.stop();


    }

    private static boolean isFinite(double v) {
        return !Double.isNaN(v) && !Double.isInfinite(v);
    }

    private static double clamp(double value, double maxAbs) {
        return Math.max(-maxAbs, Math.min(maxAbs, value));
    }

    private double getRPM() {
        // Valor absoluto: si el encoder cuenta al revés que la potencia, la velocidad sale negativa
        // y el PID creería que el shooter está parado y le daría todo.
        double ticksPerSec = Math.abs(shooter.getVelocity());
        /* return (ticksPerSec / ENCODER_CPR) * 60.0 / ULTRA_RATIO
         * MOTOR_PULLEY_TEETH / FLYWHEEL_PULLEY_TEETH;*/
        return ticksPerSec;
    }
}
