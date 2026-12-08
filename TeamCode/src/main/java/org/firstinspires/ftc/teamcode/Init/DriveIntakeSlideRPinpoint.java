package org.firstinspires.ftc.teamcode.Init;

import com.qualcomm.hardware.gobilda.GoBildaPinpointDriver;
import com.qualcomm.hardware.limelightvision.LLResult;
import com.qualcomm.hardware.limelightvision.Limelight3A;
import com.qualcomm.hardware.lynx.LynxModule;
import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;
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
 * TeleOp principal: chasis field-centric, torreta que apunta a la Hive con la odometría
 * (goBILDA Pinpoint) y la Limelight corrigiendo sus pequeños errores, shooter con PID y
 * ráfagas, e intake de dos motores.
 *
 * Antes de dar INIT: torreta apuntando AL FRENTE (ahí se pone su cero).
 * Antes de dar START: robot en su marca del Loading Zone rojo, VIENDO la Hive.
 *
 * Gamepad 1: stick izq. = mover, stick der. = girar, A = lento,
 *            Y = recalibrar el frente (solo con el robot viendo hacia donde arrancó),
 *            R1 = agarrar con los dos motores, L1 = soltar con los dos,
 *            R2 = agarrar solo con mI1, L2 = soltar solo con mI1.
 * Gamepad 2: dpad derecha/izquierda = RPM +/- 25, X = apagar shooter,
 *            LB/RB = elegir parámetro del ajuste en vivo, Y/A = subirlo/bajarlo,
 *            stick der. = torreta a mano (mientras lo mueves), dpad abajo = centrar torreta,
 *            dpad arriba = invertir el sentido de la torreta (si apunta al revés).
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
    // TORRETA (misma lógica que "Torreta Odometría")
    // =====================================================================
    // Motor goBILDA 5203 de 1150 RPM (145.1 ticks por vuelta) con engranes 120T/24T = 5:1.
    private static final double TICKS_PER_DEGREE = 145.1 * 5.0 / 360.0; // ≈ 2.02
    // true = con potencia positiva la torreta gira a la DERECHA (horario visto desde arriba).
    // Si apunta al lado contrario, se invierte en vivo con dpad arriba (gamepad 2).
    private static final boolean TURRET_POSITIVE_IS_CLOCKWISE = true;
    // La torreta gira como máximo 180° hacia cada lado desde el frente (de -180° a 180°).
    private static final double AIM_LIMIT_DEG = 180.0;  // hasta dónde apunta sola
    private static final double MAX_ANGLE_DEG = 180.0;  // corte de potencia (seguridad)

    // =====================================================================
    // LIMELIGHT (corrige los pequeños errores de la odometría)
    // =====================================================================
    // La cámara va en la torreta. Cuando ve el tag de la Hive, mide cuántos grados está
    // corrido el objetivo y aprende poco a poco una corrección que se suma al apuntado.
    // Pipelines 0, 1 y 2 (ya configurados en la cámara). Si no ve el tag, cambia al siguiente.
    private static final int LL_PIPELINE_COUNT = 3;
    private static final double LL_SWITCH_S = 0.3;       // tiempo sin ver el tag antes de cambiar
    private static final double LL_GAIN = 0.10;          // qué tanto aprende de cada imagen
    private static final double LL_GATE_DEG = 15.0;      // si el error es mayor, no le cree
    private static final double LL_MAX_CORRECTION_DEG = 10.0;
    private static final double LL_MAX_CHASSIS_TURN_DPS = 60.0;  // solo aprende si el robot gira lento
    private static final double LL_MAX_TURRET_DPS = 120.0;       // y la torreta no va rápida
    private static final int HISTORY_SIZE = 64;          // vueltas guardadas para compensar el retraso

    private static final double TURRET_KP = 0.010;  // potencia por grado de error
    private static final double TURRET_KF = 0.0007; // potencia por °/s que debe girar (~1 / vel. máxima)
    private static final double TURRET_KD = 0.001;  // potencia por °/s de diferencia de velocidad
    private static final double MAX_VELOCITY_TERM = 0.3;
    private static final double DEADZONE_DEG = 1.0;
    private static final double MIN_TURRET_POWER = 0.04;  // para vencer la fricción estando quieta
    private static final double MAX_TURRET_POWER = 0.8;
    private static final double LIMIT_APPROACH_GAIN = 0.01; // frena al acercarse al límite
    private static final double MANUAL_TURRET_POWER = 0.3;
    private static final double CENTER_KP = 0.01;
    private static final double CENTER_MAX_POWER = 0.3;
    private static final double SOFT_START_S = 1.0;     // la potencia máxima sube en este tiempo
    private static final double SOFT_START_POWER = 0.3; // potencia máxima al dar START

    // =====================================================================
    // CHASIS
    // =====================================================================
    private static final double SHOOT_SPEED_SCALE = 0.45; // velocidad del chasis con "A" (gamepad 1)

    // =====================================================================
    // SHOOTER
    // =====================================================================
    private DcMotorEx shooter;
    private DcMotorEx turret;
    // mI1/mI2 (motores del intake) viven en Robot, como robot.mI1 / robot.mI2.
    private VoltageSensor batteryVoltageSensor;

    // Tolerancia de RPM para disparo
    private static final double RPM_TOLERANCE = 25.0;

    private final double ENCODER_CPR = 28.0;
    private final double ULTRA_RATIO = 2.89;

    private double kS = 0.08;
    private double kV = 0.000488;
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
    private static final String[] TUNABLE_NAMES = {"kP", "kI", "kV", "Boost ráfaga"};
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

    private static final double INTAKE_POWER_SCALE = 0.8;

    @Override
    public void runOpMode() {

        Chassis chassis = new Chassis(hardwareMap, telemetry, this);
        Robot robot = new Robot(hardwareMap, telemetry);

        List<LynxModule> allHubs = hardwareMap.getAll(LynxModule.class);
        for (LynxModule module : allHubs) {
            module.setBulkCachingMode(LynxModule.BulkCachingMode.AUTO);
        }

        batteryVoltageSensor = hardwareMap.voltageSensor.iterator().next();

        shooter = hardwareMap.get(DcMotorEx.class, "shooter");
        shooter.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);
        shooter.setDirection(DcMotor.Direction.REVERSE);
        shooter.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.FLOAT);

        turret = hardwareMap.get(DcMotorEx.class, "turret");
        turret.setDirection(DcMotor.Direction.REVERSE);
        turret.setMode(DcMotor.RunMode.STOP_AND_RESET_ENCODER);
        turret.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);
        turret.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);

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
        Limelight3A limelight = hardwareMap.tryGet(Limelight3A.class, "limelight");
        if (limelight != null) {
            limelight.pipelineSwitch(0);
            limelight.setPollRateHz(100);
            limelight.start();
            telemetry.addLine("Limelight ENCONTRADA (corrige la odometría)");
        } else {
            telemetry.addLine("!! Limelight NO ENCONTRADA (nombre \"limelight\"): se apunta solo con odometría.");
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

        // Estado de la torreta
        double turretSign = TURRET_POSITIVE_IS_CLOCKWISE ? -1.0 : 1.0;
        boolean lastDpadUp = false;
        double lastRawTarget = 0.0;
        boolean haveLastTarget = false;
        double targetRate = 0.0;
        double turretRate = 0.0;
        double turretTarget = 0.0;

        // Corrección de la Limelight e historial (tiempo, ángulo de torreta, objetivo de odometría)
        // para comparar cada imagen con lo que pasaba cuando se tomó, no con lo de ahora.
        double llCorrection = 0.0;
        double llLastError = Double.NaN;
        String llStatus = limelight == null ? "sin cámara" : "buscando el tag";
        double[] histTime = new double[HISTORY_SIZE];
        double[] histTurret = new double[HISTORY_SIZE];
        double[] histOdomTarget = new double[HISTORY_SIZE];
        int histCount = 0;
        int histHead = 0;
        ElapsedTime clock = new ElapsedTime();
        double goodX = 0.0, goodY = 0.0, goodHeading = 0.0;
        boolean poseOk = false;
        int llPipeline = 0;
        ElapsedTime llSearchTimer = new ElapsedTime();
        ElapsedTime loopTimer = new ElapsedTime();
        ElapsedTime startTimer = new ElapsedTime();

        pidTimer.reset();
        boostTimer.reset();
        armTimer.reset();
        telemetryTimer.reset();
        lastRPM = getRPM();
        shooterRpmFiltered = lastRPM;

        while (opModeIsActive()) {
            double loopDt = Math.max(loopTimer.seconds(), 1e-3);
            loopTimer.reset();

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
            if (!isFinite(chassisTurnDps)) chassisTurnDps = 999.0; // dato inválido: no aprender

            // =========================================================
            // 2. TORRETA (apunta a la Hive con la odometría)
            // =========================================================
            boolean dpadUp = gamepad2.dpad_up;
            if (dpadUp && !lastDpadUp) {
                turretSign = -turretSign;
                haveLastTarget = false; // el objetivo cambia de lado: no medir un "salto" como velocidad
                llCorrection = 0.0;     // la corrección aprendida era para el otro sentido
                histCount = 0;
            }
            lastDpadUp = dpadUp;

            double turretAngle = turret.getCurrentPosition() / TICKS_PER_DEGREE;
            turretRate += 0.3 * (turret.getVelocity() / TICKS_PER_DEGREE - turretRate);

            // Dirección a la Hive según la odometría (sin corrección), en grados de torreta.
            double odomTarget = 0.0;
            if (pinpoint != null) {
                double bearing = Math.toDegrees(Math.atan2(GOAL_Y_IN - odomY, GOAL_X_IN - odomX));
                odomTarget = turretSign * AngleUnit.normalizeDegrees(bearing - headingDeg);
            }
            double now = clock.seconds();
            histTime[histHead] = now;
            histTurret[histHead] = turretAngle;
            histOdomTarget[histHead] = odomTarget;
            histHead = (histHead + 1) % HISTORY_SIZE;
            histCount = Math.min(histCount + 1, HISTORY_SIZE);

            // ---- Limelight: aprende la corrección cuando ve el tag ----
            // Si no ve el tag un rato, pasa al siguiente pipeline (0 -> 1 -> 2 -> 0...).
            if (limelight != null && pinpoint != null && poseOk) {
                LLResult result = limelight.getLatestResult();
                boolean seen = result != null && result.isValid() && result.getStaleness() <= 200
                        && result.getPipelineIndex() == llPipeline;
                if (!seen) {
                    llStatus = "no ve el tag (pipeline " + llPipeline + ")";
                    if (llSearchTimer.seconds() > LL_SWITCH_S) {
                        llPipeline = (llPipeline + 1) % LL_PIPELINE_COUNT;
                        limelight.pipelineSwitch(llPipeline);
                        llSearchTimer.reset();
                    }
                } else {
                    llSearchTimer.reset();
                    // Momento en que se tomó la imagen.
                    double ageS = (result.getStaleness() + result.getCaptureLatency()
                            + result.getTargetingLatency()) / 1000.0;
                    double imageTime = now - ageS;
                    int idx = -1;
                    double bestDt = Double.MAX_VALUE;
                    for (int i = 0; i < histCount; i++) {
                        int j = (histHead - 1 - i + HISTORY_SIZE) % HISTORY_SIZE;
                        double d = Math.abs(histTime[j] - imageTime);
                        if (d < bestDt) {
                            bestDt = d;
                            idx = j;
                        }
                    }
                    if (idx < 0 || bestDt > 0.1) {
                        llStatus = "imagen muy vieja";
                    } else {
                        double turretAtImage = histTurret[idx];
                        double odomAtImage = histOdomTarget[idx];
                        // Dirección real de la Hive (en grados de torreta) y error de la odometría.
                        double realTarget = turretAtImage - turretSign * result.getTx();
                        double odomError = AngleUnit.normalizeDegrees(realTarget - odomAtImage);
                        llLastError = odomError;
                        boolean steady = Math.abs(chassisTurnDps) < LL_MAX_CHASSIS_TURN_DPS
                                && Math.abs(turretRate) < LL_MAX_TURRET_DPS;
                        if (!isFinite(odomError)) {
                            llStatus = "dato inválido, ignorado";
                        } else if (Math.abs(odomError) > LL_GATE_DEG) {
                            llStatus = String.format("error muy grande (%.1f°), ignorado", odomError);
                        } else if (!steady) {
                            llStatus = "ve el tag (esperando que se calme)";
                        } else {
                            llCorrection += LL_GAIN * (odomError - llCorrection);
                            llCorrection = clamp(llCorrection, LL_MAX_CORRECTION_DEG);
                            llStatus = "CORRIGIENDO (pipeline " + llPipeline + ")";
                        }
                    }
                }
            }

            String turretMode;
            double turretPower;
            if (Math.abs(gamepad2.right_stick_x) > 0.1) {
                turretMode = "MANUAL";
                turretPower = gamepad2.right_stick_x * MANUAL_TURRET_POWER;
                haveLastTarget = false; // al volver a apuntar, no medir velocidad con un dato viejo
            } else if (gamepad2.dpad_down) {
                turretMode = "CENTRANDO";
                turretPower = Math.abs(turretAngle) > 1.0
                        ? clamp(-turretAngle * CENTER_KP, CENTER_MAX_POWER) : 0.0;
                haveLastTarget = false;
            } else if (pinpoint == null) {
                turretMode = "SIN ODOMETRÍA (solo manual)";
                turretPower = 0.0;
            } else if (!poseOk) {
                turretMode = "ESPERANDO ODOMETRÍA (quieta)";
                turretPower = 0.0;
                haveLastTarget = false;
            } else {
                turretMode = "APUNTANDO";
                // Dirección a la Hive según la odometría, más la corrección de la Limelight.
                double rawTarget = odomTarget + llCorrection;

                // Qué tan rápido cambia ese ángulo (al girar o desplazarse el robot), para que la
                // torreta lo acompañe al mismo tiempo en vez de ir detrás.
                if (haveLastTarget) {
                    double rate = AngleUnit.normalizeDegrees(rawTarget - lastRawTarget) / loopDt;
                    targetRate += 0.5 * (rate - targetRate);
                } else {
                    targetRate = 0.0;
                }
                lastRawTarget = rawTarget;
                haveLastTarget = true;

                // Un mismo rumbo se apunta con X o X±360. Se usa el equivalente más cercano a donde
                // está la torreta, dentro de ±AIM_LIMIT_DEG: así no acumula vueltas en los cables.
                double best = Double.NaN;
                for (int k = -1; k <= 1; k++) {
                    double c = AngleUnit.normalizeDegrees(rawTarget) + 360.0 * k;
                    if (Math.abs(c) <= AIM_LIMIT_DEG
                            && (Double.isNaN(best) || Math.abs(c - turretAngle) < Math.abs(best - turretAngle))) {
                        best = c;
                    }
                }
                double feedRate = targetRate;
                if (Double.isNaN(best)) {
                    // Sin un objetivo válido: se queda donde está, nunca se va a un tope.
                    turretMode = "SIN OBJETIVO VÁLIDO (quieta)";
                    best = turretAngle;
                    feedRate = 0.0;
                    haveLastTarget = false;
                }
                turretTarget = best;

                double error = turretTarget - turretAngle;
                boolean inDeadzone = Math.abs(error) <= DEADZONE_DEG;
                double velocityTerm = clamp(TURRET_KD * (feedRate - turretRate), MAX_VELOCITY_TERM);
                turretPower = (inDeadzone ? 0.0 : TURRET_KP * error) + TURRET_KF * feedRate + velocityTerm;
                if (!inDeadzone && Math.abs(turretPower) < MIN_TURRET_POWER && Math.abs(turretRate) < 5.0) {
                    turretPower = Math.signum(error) * MIN_TURRET_POWER;
                }

                // Frena al acercarse al límite (no llega rápido y se pasa).
                if (Math.signum(turretPower) == Math.signum(turretAngle)) {
                    double maxOut = Math.max(0.0, AIM_LIMIT_DEG - Math.abs(turretAngle)) * LIMIT_APPROACH_GAIN;
                    if (Math.abs(turretPower) > maxOut) {
                        turretPower = Math.signum(turretPower) * maxOut;
                    }
                }
            }

            // Arranque suave y tope de potencia.
            double maxTurretNow = Math.min(MAX_TURRET_POWER,
                    SOFT_START_POWER + (MAX_TURRET_POWER - SOFT_START_POWER) * startTimer.seconds() / SOFT_START_S);
            turretPower = clamp(turretPower, maxTurretNow);

            // Corte de seguridad para los cables.
            if ((turretAngle >= MAX_ANGLE_DEG && turretPower > 0)
                    || (turretAngle <= -MAX_ANGLE_DEG && turretPower < 0)) {
                turretPower = 0.0;
            }
            turret.setPower(turretPower);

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
                }
            } else if (curTuneDown && !lastTuneDown) {
                switch (tunableIndex) {
                    case 0: kP /= 1.1; break;
                    case 1: kI /= 1.1; break;
                    case 2: kV /= 1.1; break;
                    case 3: burstBoostFraction = Math.max(0.0, burstBoostFraction - 0.01); break;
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
                // Potencia máxima SOLO para recuperar la caída de un disparo real (ráfaga activa), y
                // solo hasta el objetivo BASE. El último tramo hacia el objetivo con boost lo hace el PID.
                if (!burstActive) {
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

                double feedForward = (kV * effTarget) + kS;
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
            // 5. GAMEPAD 1: CHASIS FIELD-CENTRIC (lento con "A") E INTAKE DE DOS MOTORES (AL 80%)
            // =========================================================
            double driveScale = gamepad1.a ? SHOOT_SPEED_SCALE : 1.0;
            if (gamepad1.y && pinpoint != null) {
                // Recalibra el frente: SOLO con el robot viendo hacia donde arrancó.
                pinpoint.setPosition(new Pose2D(DistanceUnit.INCH, odomX, odomY, AngleUnit.DEGREES, 0));
                headingDeg = 0.0;
                llCorrection = 0.0; // la odometría quedó recalibrada: se vuelve a aprender
                histCount = 0;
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
                telemetry.addData("Torreta", turretMode);
                telemetry.addData("Ángulo actual / objetivo", "%.0f° / %.0f°", turretAngle, turretTarget);
                telemetry.addData("Limelight", llStatus);
                telemetry.addData("Corrección Limelight / último error", "%.1f° / %s", llCorrection,
                        Double.isNaN(llLastError) ? "-" : String.format("%.1f°", llLastError));
                telemetry.addData("Odometría X / Y / heading", "%.1f\" / %.1f\" / %.0f°",
                        odomX, odomY, headingDeg);
                telemetry.addData("Shooter Target / Actual", "%.0f / %.0f RPM", targetRPM, currentRPM);
                telemetry.addData("Objetivo efectivo", "%.0f RPM%s", effTarget, burstActive ? " (BOOST ráfaga)" : "");
                telemetry.addData("Shooter listo", recovering ? "RECUPERANDO..." : (rpmEnRango ? "SÍ (RPM OK)" : "ESPERANDO..."));
                telemetry.addData("Shooter potencia / ticks/s", "%.2f / %.0f",
                        lastShooterPower, shooter.getVelocity());
                telemetry.addData("Ajuste en vivo (LB/RB elige, Y sube, A baja)",
                        "%s = %.6f", TUNABLE_NAMES[tunableIndex], getTunableValue(tunableIndex));
                telemetry.addData("Sentido torreta (dpad arriba invierte)", turretSign < 0 ? "normal" : "invertido");
                telemetry.update();
                telemetryTimer.reset();
            }
        }

        chassis.stopChassis();
        robot.mI1.setPower(0.0);
        robot.mI2.setPower(0.0);
        shooter.setPower(0.0);
        turret.setPower(0.0);
    }

    private double getTunableValue(int index) {
        switch (index) {
            case 0: return kP;
            case 1: return kI;
            case 2: return kV;
            case 3: return burstBoostFraction;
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
        return (ticksPerSec / ENCODER_CPR) * 60.0 / ULTRA_RATIO;
    }
}
