package org.firstinspires.ftc.teamcode.Init;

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
 * (goBILDA Pinpoint) y la Limelight corrigiendo sus pequeños errores, shooter con PID y
 * ráfagas, e intake de dos motores.
 *
 * Antes de dar INIT: torreta apuntando AL FRENTE (ahí se pone su cero).
 * La torreta llega hasta 90° a la izquierda y 270° a la derecha.
 * Antes de dar START: robot en su marca del Loading Zone rojo, VIENDO la Hive.
 *
 * Gamepad 1: stick izq. = mover, stick der. = girar, A = lento,
 *            Y = servo a 0, X = servo a 0.70,
 *            BACK = recalibrar el frente (solo con el robot viendo hacia donde arrancó),
 *            R1 = agarrar con los dos motores, L1 = soltar con los dos,
 *            R2 = agarrar solo con mI1, L2 = soltar solo con mI1.
 * Gamepad 2: dpad derecha/izquierda = RPM +/- 25, X = apagar shooter,
 *            LB/RB = elegir parámetro del ajuste en vivo, Y/A = subirlo/bajarlo,
 *            stick der. = torreta a mano (mientras lo mueves), dpad abajo = centrar torreta,
 *            dpad arriba = activar/desactivar la torreta (desactivada se queda quieta, pero
 *            sigue sabiendo dónde está la Hive: al activarla apunta directo).
 */
@TeleOp(name = "LimelightTurretR_Pinpoint", group = "TeleOp")
public class DriveIntakeSlideRPinpoint extends LinearOpMode {

    // =====================================================================
    // CANCHA (pulgadas), respecto a donde arranca el robot
    // =====================================================================
    // Origen = centro del robot al dar START. X = hacia el frente del robot al arrancar,
    // Y = hacia su izquierda. El robot arranca viendo la Hive, que está 70" enfrente.
    private static final double GOAL_X_IN = 70.0;
    private static final double GOAL_Y_IN = 0.0;

    // =====================================================================
    // PINPOINT
    // =====================================================================
    // Pod de adelante/atrás a 5.5" del centro hacia un lado; pod de los lados a 5 cm.
    private static final double X_POD_OFFSET_MM = 139.7;
    private static final double Y_POD_OFFSET_MM = -50.0;
    private static final GoBildaPinpointDriver.GoBildaOdometryPods POD_TYPE =
            GoBildaPinpointDriver.GoBildaOdometryPods.goBILDA_SWINGARM_POD;
    private static final GoBildaPinpointDriver.EncoderDirection X_POD_DIRECTION =
            GoBildaPinpointDriver.EncoderDirection.FORWARD;
    private static final GoBildaPinpointDriver.EncoderDirection Y_POD_DIRECTION =
            GoBildaPinpointDriver.EncoderDirection.FORWARD;

    // =====================================================================
    // TORRETA: la lógica (odometría + Limelight + límites 90° izq. / 270° der.) está en
    // TurretAimer.java, la misma que usa el autónomo.
    // =====================================================================
    private static final double MANUAL_TURRET_POWER = 0.3;

    // =====================================================================
    // SERVO (gamepad 1: Y = posición 0, X = posición 0.70)
    // =====================================================================
    private static final String SERVO_NAME = "servoEmpuje1";
    private static final double SERVO_POS_Y = 0.0;
    private static final double SERVO_POS_X = 0.70;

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

    private double kS = 0.08;
    private double kV = 0.000473;  // feedforward por RPM de flywheel (antes 0.000488 por RPM de motor)
    private double kP = 0.0050;
    private double kI = 0.0010;
    private double kD = 0.00002;

    // Recuperación agresiva del flywheel (para ráfagas): si las RPM caen más de ENTER (fracción
    // del objetivo), da potencia máxima hasta volver a quedar a menos de EXIT; luego retoma PID + feedforward.
    private static final double RECOVERY_ENTER_FRACTION = 0.03;
    private static final double RECOVERY_EXIT_FRACTION = 0.01;
    private static final double RECOVERY_POWER = 1.0;
    private boolean recovering = false;

    private double lastShooterPower = 0.0; // potencia aplicada al shooter (para telemetría)

    // Boost de objetivo en ráfagas: al detectar la caída de RPM de un disparo, sube el objetivo
    // burstBoostFraction durante la ráfaga, para que las bolas siguientes salgan desde RPM más altas.
    // Ajustable en vivo con gamepad 2 (ver sección de ajuste más abajo).
    private static final double BURST_ARM_FRACTION = 0.02;    // RPM a menos de esto del objetivo = listo
    private static final double SHOT_DETECT_FRACTION = 0.05;  // caída que se considera un disparo
    // Para armarse (poder detectar un disparo), el shooter debe estar estable cerca del objetivo
    // base por este tiempo. Así una bajada natural (fricción de los engranes, o el rebote al
    // terminar un boost) no se toma como disparo.
    private static final double BURST_ARM_STABLE_S = 0.3;
    // Al terminar la ráfaga, el boost baja en rampa en este tiempo en vez de caer de golpe.
    private static final double BOOST_RAMP_DOWN_S = 0.4;
    private double boostLevel = 0.0; // 0 = sin boost, 1 = boost completo
    private double shooterRpmFiltered = 0.0;
    private static final double SHOOTER_RPM_FILTER = 0.4;
    private final ElapsedTime armTimer = new ElapsedTime();
    private final ElapsedTime boostTimer = new ElapsedTime();
    private double burstBoostFraction = 0.08;                 // aumento del objetivo durante la ráfaga
    private static final double BURST_HOLD_SECONDS = 0.8;     // sin nuevas caídas por este tiempo = fin de la ráfaga
    private boolean burstArmed = false;
    private boolean burstActive = false;
    private double lastTargetRPM = 0.0;
    private ElapsedTime burstTimer = new ElapsedTime();

    // --- Ajuste en vivo del shooter (gamepad 2) ---
    // LB/RB eligen el parámetro; Y sube, A baja (x1.1 / ÷1.1; el boost, de 1% en 1%).
    private static final String[] TUNABLE_NAMES = {"kP", "kI", "kV", "Boost ráfaga", "FF intake"};

    // Potencia extra del shooter durante una ráfaga con el intake metiendo pelotas (R1 o R2 del
    // gamepad 1): ayuda a recuperar entre pelota y pelota. Solo entra DESPUÉS del primer tiro
    // (si entrara antes, la flywheel se pasaba de RPM y la primera pelota salía de más).
    // Ajustable en vivo ("FF intake").
    private double intakeLoadFF = 0.05;

    // Separación automática de pelotas: con el shooter prendido, si un tiro baja las RPM más de
    // FEED_PAUSE_FRACTION, el intake se PAUSA hasta que el shooter vuelva a quedar a menos de
    // FEED_RESUME_FRACTION del objetivo. Así cada pelota sale con la flywheel recuperada, aunque
    // vengan pegadas.
    private static final double FEED_PAUSE_FRACTION = 0.04;
    private static final double FEED_RESUME_FRACTION = 0.015;
    private boolean feedPaused = false;
    private int tunableIndex = 0;
    private boolean lastTuneLeft = false;
    private boolean lastTuneRight = false;
    private boolean lastTuneUp = false;
    private boolean lastTuneDown = false;

    private double integralSum = 0.0;
    private double maxIntegralPowerContribution = 0.25;
    private double lastRPM = 0.0; // derivada sobre la medición (sin "golpe" al cambiar el objetivo)
    private ElapsedTime pidTimer = new ElapsedTime();
    private ElapsedTime telemetryTimer = new ElapsedTime();

    private double targetRPM = 0.0;

    private static final double INTAKE_POWER_SCALE = 1.0; // 100% (antes 0.8)

    @Override
    public void runOpMode() {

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

        TurretAimer aimer = new TurretAimer(hardwareMap, GOAL_X_IN, GOAL_Y_IN);
        Servo servo = hardwareMap.tryGet(Servo.class, SERVO_NAME);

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
        telemetry.addLine(aimer.hasLimelight() ? "Limelight ENCONTRADA (corrige la odometría)"
                : "!! Limelight NO ENCONTRADA (nombre \"limelight\"): se apunta solo con odometría.");
        if (servo == null) {
            telemetry.addLine("!! Servo \"" + SERVO_NAME + "\" NO ENCONTRADO: X/Y del gamepad 1 no hacen nada.");
        }
        telemetry.addLine("Torreta AL FRENTE. Robot en su marca viendo la Hive. Luego START.");
        telemetry.update();

        waitForStart();

        // El origen es la posición de arranque. Se espera (máx. 0.3 s) a que el Pinpoint ya lo
        // reporte, para no apuntar con una posición vieja en las primeras vueltas.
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

        boolean lastDpadRight = false;
        boolean lastDpadLeft = false;

        boolean lastDpadUp = false;
        boolean turretEnabled = true;
        double goodX = 0.0, goodY = 0.0, goodHeading = 0.0;
        boolean poseOk = false;
        aimer.start();

        pidTimer.reset();
        boostTimer.reset();
        armTimer.reset();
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
            // dpad arriba: activa/desactiva el apuntado. La odometría y la corrección de la
            // Limelight se siguen actualizando siempre, así que al activarla apunta directo.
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

            // Servo: Y = 0, X = 0.70.
            if (servo != null) {
                if (gamepad1.y) {
                    servo.setPosition(SERVO_POS_Y);
                } else if (gamepad1.x) {
                    servo.setPosition(SERVO_POS_X);
                }
            }

            // =========================================================
            // 3. GAMEPAD 2: CONTROL DE RPM (DE 25 EN 25) Y AJUSTE EN VIVO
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

            if (gamepad2.x) {
                targetRPM = 0.0;
            }

            // Ajuste en vivo del shooter: LB/RB elige el parámetro, Y sube y A baja.
            boolean curTuneLeft = gamepad2.left_bumper;
            if (curTuneLeft && !lastTuneLeft) {
                tunableIndex = (tunableIndex + TUNABLE_NAMES.length - 1) % TUNABLE_NAMES.length;
            }
            lastTuneLeft = curTuneLeft;

            boolean curTuneRight = gamepad2.right_bumper;
            if (curTuneRight && !lastTuneRight) {
                tunableIndex = (tunableIndex + 1) % TUNABLE_NAMES.length;
            }
            lastTuneRight = curTuneRight;

            boolean curTuneUp = gamepad2.y;
            boolean curTuneDown = gamepad2.a;
            if (curTuneUp && !lastTuneUp) {
                switch (tunableIndex) {
                    case 0: kP *= 1.1; break;
                    case 1: kI *= 1.1; break;
                    case 2: kV *= 1.1; break;
                    case 3: burstBoostFraction = Math.min(0.30, burstBoostFraction + 0.01); break;
                    case 4: intakeLoadFF = Math.min(0.30, intakeLoadFF + 0.01); break;
                }
            } else if (curTuneDown && !lastTuneDown) {
                switch (tunableIndex) {
                    case 0: kP /= 1.1; break;
                    case 1: kI /= 1.1; break;
                    case 2: kV /= 1.1; break;
                    case 3: burstBoostFraction = Math.max(0.0, burstBoostFraction - 0.01); break;
                    case 4: intakeLoadFF = Math.max(0.0, intakeLoadFF - 0.01); break;
                }
            }
            lastTuneUp = curTuneUp;
            lastTuneDown = curTuneDown;

            // =========================================================
            // 4. PID DEL SHOOTER (con recuperación agresiva para ráfagas)
            // =========================================================
            // RPM filtradas: la lectura del encoder del shooter trae ruido, y multiplicado por kP
            // hacía brincar la potencia sin disparar. Con el filtro se mueve en un rango angosto.
            shooterRpmFiltered += SHOOTER_RPM_FILTER * (getRPM() - shooterRpmFiltered);
            double currentRPM = shooterRpmFiltered;
            // ¿El intake está metiendo pelotas? (R1 = los dos motores, R2 = solo mI1)
            boolean intakeFeeding = targetRPM > 0
                    && (gamepad1.right_bumper || gamepad1.right_trigger > 0.2);
            // Pausa del intake mientras la flywheel se recupera de un tiro (respecto al objetivo BASE).
            if (targetRPM <= 0) {
                feedPaused = false;
            } else if (!feedPaused && currentRPM < targetRPM * (1.0 - FEED_PAUSE_FRACTION)) {
                feedPaused = true;
            } else if (feedPaused && currentRPM >= targetRPM * (1.0 - FEED_RESUME_FRACTION)) {
                feedPaused = false;
            }

            // Boost del objetivo durante la ráfaga. Detecta solo disparos reales: antes una bajada
            // natural activaba el boost, la recuperación se pasaba, al terminar el boost el PID
            // cortaba, el shooter bajaba de más y eso contaba como otro disparo (arrancar y frenar).
            if (targetRPM != lastTargetRPM) {
                lastTargetRPM = targetRPM;
                burstArmed = false;
                burstActive = false;
                boostLevel = 0.0;
                armTimer.reset();
            }
            double dtBoost = boostTimer.seconds();
            boostTimer.reset();
            if (targetRPM <= 0) {
                burstArmed = false;
                burstActive = false;
                boostLevel = 0.0;
            } else {
                boolean nearTarget =
                        Math.abs(currentRPM - targetRPM) <= targetRPM * BURST_ARM_FRACTION;
                if (!nearTarget) {
                    armTimer.reset();
                }
                // Se arma solo tras estar estable cerca del objetivo BASE un rato.
                if (!burstActive && nearTarget && armTimer.seconds() >= BURST_ARM_STABLE_S) {
                    burstArmed = true;
                }
                // Disparo = caída de más de 5% (estando armado, o durante una ráfaga ya activa).
                boolean shotDrop = currentRPM < targetRPM * (1.0 - SHOT_DETECT_FRACTION);
                if (shotDrop && (burstArmed || burstActive)) {
                    burstActive = true;
                    burstArmed = false;
                    burstTimer.reset();
                }
                if (burstActive && burstTimer.seconds() > BURST_HOLD_SECONDS) {
                    burstActive = false;
                    armTimer.reset(); // para volver a armarse debe estabilizarse otra vez
                }
                // El boost entra completo al detectar el disparo y, al terminar la ráfaga, baja en
                // rampa: así el PID no corta la potencia de golpe.
                if (burstActive) {
                    boostLevel = 1.0;
                } else {
                    boostLevel = Math.max(0.0, boostLevel - dtBoost / BOOST_RAMP_DOWN_S);
                }
            }
            double effTarget = targetRPM * (1.0 + burstBoostFraction * boostLevel);

            double error = effTarget - currentRPM;
            double dt = pidTimer.seconds();
            pidTimer.reset();

            // Derivada sobre la medición: no da picos cuando effTarget salta por el boost
            double derivative = dt > 0 ? -(currentRPM - lastRPM) / dt : 0.0;
            lastRPM = currentRPM;

            if (targetRPM <= 0) {
                shooter.setPower(0.0);
                lastShooterPower = 0.0;
                integralSum = 0.0;
                recovering = false;
            } else {
                // Potencia máxima para recuperar la caída de un disparo (ráfaga o intake metiendo), y
                // solo hasta el objetivo BASE. El último tramo hacia el objetivo con boost lo hace el PID.
                // También mientras el intake mete pelotas (R1/R2): así recupera en cada pelota
                // aunque la caída no alcance a contar como "disparo" de ráfaga.
                if (!burstActive && !intakeFeeding) {
                    recovering = false;
                } else if (!recovering && currentRPM < targetRPM * (1.0 - RECOVERY_ENTER_FRACTION)) {
                    recovering = true;
                } else if (recovering && currentRPM >= targetRPM * (1.0 - RECOVERY_EXIT_FRACTION)) {
                    recovering = false;
                }

                if (!recovering && Math.abs(error) < 150.0) {
                    integralSum += error * dt;
                    double maxIntegralSum = maxIntegralPowerContribution / kI;
                    integralSum = Math.min(maxIntegralSum, Math.max(-maxIntegralSum, integralSum));
                }

                double feedForward = (kV * effTarget) + kS
                        + (intakeFeeding && burstActive ? intakeLoadFF : 0.0);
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
                aimer.resetCorrection(); // la odometría quedó recalibrada: se vuelve a aprender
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
                mi2Power = 1.0 * INTAKE_POWER_SCALE;
            } else if (gamepad1.left_bumper) {
                mi1Power = -1.0 * INTAKE_POWER_SCALE;
                mi2Power = -1.0 * INTAKE_POWER_SCALE;
            }

            if (gamepad1.right_trigger > 0.2) {
                mi1Power = 1.0 * INTAKE_POWER_SCALE;
            } else if (gamepad1.left_trigger > 0.2) {
                mi1Power = -1.0 * INTAKE_POWER_SCALE;
            }

            // Con el shooter prendido, si la flywheel se está recuperando de un tiro, el intake
            // espera (solo cuando va hacia adentro; soltar con L1/L2 funciona siempre).
            if (targetRPM > 0 && feedPaused) {
                if (mi1Power > 0) mi1Power = 0.0;
                if (mi2Power > 0) mi2Power = 0.0;
            }

            robot.mI1.setPower(mi1Power);
            robot.mI2.setPower(mi2Power);

            // =========================================================
            // 6. TELEMETRÍA CONTROLADA (Cada 100ms)
            // =========================================================
            if (telemetryTimer.milliseconds() > 100) {
                // Listo si está en o por encima del objetivo (durante el boost va más arriba a propósito)
                boolean rpmEnRango = targetRPM > 0 && currentRPM >= targetRPM - RPM_TOLERANCE;
                // Para armar la tabla de RPM por distancia: anota estos dos números cuando el tiro
                // entre bien. La distancia es del centro del robot a la Hive, por el piso.
                double distToHiveIn = Math.hypot(GOAL_X_IN - odomX, GOAL_Y_IN - odomY);
                telemetry.addData("DISTANCIA A LA HIVE / RPM", "%.2f m  /  %.0f RPM",
                        distToHiveIn * 0.0254, targetRPM);
                telemetry.addData("Torreta (dpad arriba activa/desactiva)",
                        turretEnabled ? aimer.getMode() : "DESACTIVADA (sigue la Hive en memoria)");
                telemetry.addData("Ángulo actual / objetivo", "%.0f° / %.0f°", aimer.getAngle(), aimer.getTarget());
                telemetry.addData("Limelight", aimer.getLimelightStatus());
                telemetry.addData("Corrección Limelight / último error", "%.1f° / %s", aimer.getCorrection(),
                        Double.isNaN(aimer.getLastError()) ? "-" : String.format("%.1f°", aimer.getLastError()));
                if (servo != null) {
                    telemetry.addData("Servo (Y = 0, X = 0.70)", "%.2f", servo.getPosition());
                }
                telemetry.addData("Odometría X / Y / heading", "%.1f\" / %.1f\" / %.0f°",
                        odomX, odomY, headingDeg);
                telemetry.addData("Shooter Target / Actual", "%.0f / %.0f RPM", targetRPM, currentRPM);
                telemetry.addData("Objetivo efectivo", "%.0f RPM%s", effTarget, burstActive ? " (BOOST ráfaga)" : "");
                telemetry.addData("Intake al shooter", !intakeFeeding ? "no"
                        : feedPaused ? "EN PAUSA (esperando que se recupere la flywheel)"
                        : burstActive ? String.format("SÍ (+%.2f de potencia)", intakeLoadFF) : "SÍ");
                telemetry.addData("Shooter listo", recovering ? "RECUPERANDO..." : (rpmEnRango ? "SÍ (RPM OK)" : "ESPERANDO..."));
                telemetry.addData("Shooter potencia / ticks/s", "%.2f / %.0f",
                        lastShooterPower, shooter.getVelocity());
                telemetry.addData("Ajuste en vivo (LB/RB elige, Y sube, A baja)",
                        "%s = %.6f", TUNABLE_NAMES[tunableIndex], getTunableValue(tunableIndex));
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

    private double getTunableValue(int index) {
        switch (index) {
            case 0: return kP;
            case 1: return kI;
            case 2: return kV;
            case 3: return burstBoostFraction;
            case 4: return intakeLoadFF;
            default: return 0.0;
        }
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
        return (ticksPerSec / ENCODER_CPR) * 60.0 / ULTRA_RATIO
                * MOTOR_PULLEY_TEETH / FLYWHEEL_PULLEY_TEETH;
    }
}
