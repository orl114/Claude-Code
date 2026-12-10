package org.firstinspires.ftc.teamcode.Init;

import com.qualcomm.hardware.limelightvision.LLResult;
import com.qualcomm.hardware.limelightvision.Limelight3A;
import com.qualcomm.robotcore.hardware.DcMotor;
import com.qualcomm.robotcore.hardware.DcMotorEx;
import com.qualcomm.robotcore.hardware.HardwareMap;
import com.qualcomm.robotcore.util.ElapsedTime;

import org.firstinspires.ftc.robotcore.external.navigation.AngleUnit;

/**
 * Torreta que apunta sola a la Hive con la odometría (Pinpoint), con la Limelight corrigiendo
 * los pequeños errores. La usan el TeleOp y el autónomo, así las dos se comportan igual.
 *
 * Torreta AL FRENTE al dar INIT: ahí se pone su cero.
 * Alcance: LIMIT_LEFT_DEG hacia la izquierda y LIMIT_RIGHT_DEG hacia la derecha.
 */
public class TurretAimer {

    // ===== Mecánica =====
    // Motor goBILDA 5203 de 1150 RPM (145.1 ticks por vuelta) con engranes 120T/24T = 5:1.
    public static final double TICKS_PER_DEGREE = 145.1 * 5.0 / 360.0; // ≈ 2.02
    // true = con potencia positiva la torreta gira a la DERECHA (horario visto desde arriba).
    public static final boolean TURRET_POSITIVE_IS_CLOCKWISE = true;

    // ===== Límites (grados desde el frente) =====
    public static final double LIMIT_LEFT_DEG = 90.0;
    public static final double LIMIT_RIGHT_DEG = 270.0;
    // En grados del encoder (positivo = potencia positiva).
    private static final double ANGLE_MAX = TURRET_POSITIVE_IS_CLOCKWISE ? LIMIT_RIGHT_DEG : LIMIT_LEFT_DEG;
    private static final double ANGLE_MIN = TURRET_POSITIVE_IS_CLOCKWISE ? -LIMIT_LEFT_DEG : -LIMIT_RIGHT_DEG;

    // ===== Control =====
    private static final double TURRET_KP = 0.010;  // potencia por grado de error
    private static final double TURRET_KF = 0.0007; // potencia por °/s que debe girar (~1 / vel. máxima)
    private static final double TURRET_KD = 0.001;  // potencia por °/s de diferencia de velocidad
    private static final double MAX_VELOCITY_TERM = 0.3;
    private static final double DEADZONE_DEG = 1.0;
    private static final double MIN_TURRET_POWER = 0.04;  // para vencer la fricción estando quieta
    private static final double MAX_TURRET_POWER = 0.8;
    private static final double LIMIT_APPROACH_GAIN = 0.01; // frena al acercarse al límite
    private static final double CENTER_KP = 0.01;
    private static final double CENTER_MAX_POWER = 0.3;
    private static final double SOFT_START_S = 1.0;     // la potencia máxima sube en este tiempo
    private static final double SOFT_START_POWER = 0.3; // potencia máxima al arrancar

    // ===== Limelight (corrige los pequeños errores de la odometría) =====
    // La cámara va en la torreta. Pipelines 0, 1 y 2 (ya configurados en la cámara): si no ve el
    // tag, cambia al siguiente.
    private static final int LL_PIPELINE_COUNT = 3;
    private static final double LL_SWITCH_S = 0.3;       // tiempo sin ver el tag antes de cambiar
    private static final double LL_GAIN = 0.10;          // qué tanto aprende de cada imagen
    private static final double LL_GATE_DEG = 15.0;      // si el error es mayor, no le cree
    private static final double LL_MAX_CORRECTION_DEG = 10.0;
    private static final double LL_MAX_CHASSIS_TURN_DPS = 60.0;  // solo aprende si el robot gira lento
    private static final double LL_MAX_TURRET_DPS = 120.0;       // y la torreta no va rápida
    private static final int HISTORY_SIZE = 64;          // vueltas guardadas para compensar el retraso

    private final DcMotorEx turret;
    private final Limelight3A limelight;
    private final double goalX, goalY;

    private double turretSign = TURRET_POSITIVE_IS_CLOCKWISE ? -1.0 : 1.0;
    private double lastRawTarget = 0.0;
    private boolean haveLastTarget = false;
    private double targetRate = 0.0;
    private double turretRate = 0.0;
    private double turretAngle = 0.0;
    private double turretTarget = 0.0;
    private String mode = "-";
    private double maxPower = MAX_TURRET_POWER;

    private double llCorrection = 0.0;
    private double llLastError = Double.NaN;
    private String llStatus;
    private int llPipeline = 0;
    private final double[] histTime = new double[HISTORY_SIZE];
    private final double[] histTurret = new double[HISTORY_SIZE];
    private final double[] histOdomTarget = new double[HISTORY_SIZE];
    private int histCount = 0;
    private int histHead = 0;

    private final ElapsedTime clock = new ElapsedTime();
    private final ElapsedTime loopTimer = new ElapsedTime();
    private final ElapsedTime startTimer = new ElapsedTime();
    private final ElapsedTime llSearchTimer = new ElapsedTime();

    /** goalX/goalY: posición de la Hive en pulgadas, respecto a donde arranca el robot. */
    public TurretAimer(HardwareMap hardwareMap, double goalX, double goalY) {
        this.goalX = goalX;
        this.goalY = goalY;
        turret = hardwareMap.get(DcMotorEx.class, "turret");
        turret.setDirection(DcMotor.Direction.REVERSE);
        turret.setMode(DcMotor.RunMode.STOP_AND_RESET_ENCODER);
        turret.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);
        turret.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);
        turret.setPower(0.0);

        limelight = hardwareMap.tryGet(Limelight3A.class, "limelight");
        if (limelight != null) {
            limelight.pipelineSwitch(0);
            limelight.setPollRateHz(100);
            limelight.start();
        }
        llStatus = limelight == null ? "sin cámara" : "buscando el tag";
    }

    public boolean hasLimelight() {
        return limelight != null;
    }

    /** Llamar justo después de waitForStart(). */
    public void start() {
        clock.reset();
        loopTimer.reset();
        startTimer.reset();
        llSearchTimer.reset();
    }

    /** Invierte el sentido de apuntado (por si apunta al lado contrario). */
    public void flipSign() {
        turretSign = -turretSign;
        haveLastTarget = false; // el objetivo cambia de lado: no medir un "salto" como velocidad
        resetCorrection();      // la corrección aprendida era para el otro sentido
    }

    /** Borra la corrección de la Limelight (p. ej., al recalibrar la odometría). */
    public void resetCorrection() {
        llCorrection = 0.0;
        histCount = 0;
    }

    /**
     * Una vuelta de control.
     * poseOk: la odometría tiene una posición válida (si no, la torreta se queda quieta).
     * manualPower: potencia a mano (NaN = sin control manual).
     * center: true = llevar la torreta al frente.
     */
    public void update(boolean poseOk, double x, double y, double headingDeg, double chassisTurnDps,
                       double manualPower, boolean center) {
        double loopDt = Math.max(loopTimer.seconds(), 1e-3);
        loopTimer.reset();
        if (!isFinite(chassisTurnDps)) chassisTurnDps = 999.0; // dato inválido: no aprender

        turretAngle = turret.getCurrentPosition() / TICKS_PER_DEGREE;
        turretRate += 0.3 * (turret.getVelocity() / TICKS_PER_DEGREE - turretRate);

        // Dirección a la Hive según la odometría (sin corrección), en grados de torreta.
        double odomTarget = 0.0;
        if (poseOk) {
            double bearing = Math.toDegrees(Math.atan2(goalY - y, goalX - x));
            odomTarget = turretSign * AngleUnit.normalizeDegrees(bearing - headingDeg);
        }
        double now = clock.seconds();
        histTime[histHead] = now;
        histTurret[histHead] = turretAngle;
        histOdomTarget[histHead] = odomTarget;
        histHead = (histHead + 1) % HISTORY_SIZE;
        histCount = Math.min(histCount + 1, HISTORY_SIZE);

        if (poseOk) {
            updateLimelight(now, chassisTurnDps);
        }

        double power;
        if (!Double.isNaN(manualPower)) {
            mode = "MANUAL";
            power = manualPower;
            haveLastTarget = false; // al volver a apuntar, no medir velocidad con un dato viejo
        } else if (center) {
            mode = "CENTRANDO";
            power = Math.abs(turretAngle) > 1.0 ? clamp(-turretAngle * CENTER_KP, CENTER_MAX_POWER) : 0.0;
            haveLastTarget = false;
        } else if (!poseOk) {
            mode = "ESPERANDO ODOMETRÍA (quieta)";
            power = 0.0;
            haveLastTarget = false;
        } else {
            mode = "APUNTANDO";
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

            // Un mismo rumbo se apunta con X o X±360. Se usa el equivalente que cabe entre los
            // límites (si caben dos, el más cercano a donde está la torreta).
            double best = Double.NaN;
            for (int k = -1; k <= 1; k++) {
                double c = AngleUnit.normalizeDegrees(rawTarget) + 360.0 * k;
                if (c >= ANGLE_MIN && c <= ANGLE_MAX
                        && (Double.isNaN(best) || Math.abs(c - turretAngle) < Math.abs(best - turretAngle))) {
                    best = c;
                }
            }
            double feedRate = targetRate;
            if (Double.isNaN(best)) {
                // Sin un objetivo válido: se queda donde está, nunca se va a un tope.
                mode = "SIN OBJETIVO VÁLIDO (quieta)";
                best = turretAngle;
                feedRate = 0.0;
                haveLastTarget = false;
            }
            turretTarget = best;

            double error = turretTarget - turretAngle;
            boolean inDeadzone = Math.abs(error) <= DEADZONE_DEG;
            double velocityTerm = clamp(TURRET_KD * (feedRate - turretRate), MAX_VELOCITY_TERM);
            power = (inDeadzone ? 0.0 : TURRET_KP * error) + TURRET_KF * feedRate + velocityTerm;
            if (!inDeadzone && Math.abs(power) < MIN_TURRET_POWER && Math.abs(turretRate) < 5.0) {
                power = Math.signum(error) * MIN_TURRET_POWER;
            }

            // Frena al acercarse a cada límite (no llega rápido y se pasa).
            double room = power > 0 ? ANGLE_MAX - turretAngle : turretAngle - ANGLE_MIN;
            double maxOut = Math.max(0.0, room) * LIMIT_APPROACH_GAIN;
            if (Math.abs(power) > maxOut) {
                power = Math.signum(power) * maxOut;
            }
        }

        // Arranque suave y tope de potencia.
        double maxNow = Math.min(maxPower,
                SOFT_START_POWER + (MAX_TURRET_POWER - SOFT_START_POWER) * startTimer.seconds() / SOFT_START_S);
        power = clamp(power, maxNow);

        // Corte de seguridad para los cables (también a mano).
        if ((turretAngle >= ANGLE_MAX && power > 0) || (turretAngle <= ANGLE_MIN && power < 0)) {
            power = 0.0;
        }
        turret.setPower(power);
    }

    private void updateLimelight(double now, double chassisTurnDps) {
        if (limelight == null) {
            return;
        }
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
            return;
        }
        llSearchTimer.reset();

        // Se compara la imagen con lo que pasaba cuando se tomó, no con lo de ahora.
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
            return;
        }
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

    /** Tope de potencia de la torreta (por defecto MAX_TURRET_POWER). */
    public void setMaxPower(double maxPower) {
        this.maxPower = Math.min(MAX_TURRET_POWER, Math.abs(maxPower));
    }

    public void stop() {
        turret.setPower(0.0);
    }

    public String getMode() { return mode; }
    public double getAngle() { return turretAngle; }
    public double getTarget() { return turretTarget; }
    public String getLimelightStatus() { return llStatus; }
    public double getCorrection() { return llCorrection; }
    public double getLastError() { return llLastError; }
    public boolean isInverted() { return turretSign > 0 == TURRET_POSITIVE_IS_CLOCKWISE; }

    private static boolean isFinite(double v) {
        return !Double.isNaN(v) && !Double.isInfinite(v);
    }

    private static double clamp(double value, double maxAbs) {
        return Math.max(-maxAbs, Math.min(maxAbs, value));
    }
}
