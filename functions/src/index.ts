import {initializeApp} from "firebase-admin/app";
import {getAuth} from "firebase-admin/auth";
import {getFirestore, FieldValue} from "firebase-admin/firestore";
import {onCall, HttpsError} from "firebase-functions/v2/https";

initializeApp();

const db = getFirestore();
/**
 * Normalizes and validates a phone number.
 * @param {string} value The phone number entered by the user.
 * @return {string} The normalized phone number with country code.
 */
function normalizePhone(value: string): string {
  let digits = value.replace(/\D/g, "");

  if (digits.length === 10) {
    digits = `91${digits}`;
  } else if (digits.length === 11 && digits.startsWith("0")) {
    digits = `91${digits.slice(1)}`;
  }

  if (!/^[1-9]\d{7,14}$/.test(digits)) {
    throw new HttpsError(
      "invalid-argument",
      "Enter a valid phone number."
    );
  }

  return digits;
}
/**
 * Creates a guard account after verifying administrator permissions.
 */
export const createGuardAccount = onCall(
  {region: "asia-south1"},
  async (request) => {
    if (!request.auth) {
      throw new HttpsError(
        "unauthenticated",
        "Please sign in first."
      );
    }

    const adminDoc = await db
      .collection("users")
      .doc(request.auth.uid)
      .get();

    if (
      !adminDoc.exists ||
      adminDoc.get("role") !== "admin" ||
      adminDoc.get("active") !== true
    ) {
      throw new HttpsError(
        "permission-denied",
        "Only an active Admin can create Guard accounts."
      );
    }

    const fullName =
      typeof request.data?.fullName === "string" ?
        request.data.fullName.trim() :
        "";

    const phoneNumber =
      typeof request.data?.phoneNumber === "string" ?
        request.data.phoneNumber.trim() :
        "";

    const password =
      typeof request.data?.password === "string" ?
        request.data.password :
        "";

    if (fullName.length < 2 || fullName.length > 100) {
      throw new HttpsError(
        "invalid-argument",
        "Enter a valid Guard name."
      );
    }

    if (password.length < 10 || password.length > 128) {
      throw new HttpsError(
        "invalid-argument",
        "The initial password must contain at least 10 characters."
      );
    }

    const digits = normalizePhone(phoneNumber);
    const authEmail =
      `${digits}@guard.uniformcompliance.test`;

    let createdUid: string | undefined;

    try {
      const user = await getAuth().createUser({
        email: authEmail,
        password,
        displayName: fullName,
        disabled: false,
      });

      createdUid = user.uid;

      await db.collection("users").doc(user.uid).create({
        displayName: fullName,
        phoneNumber: `+${digits}`,
        role: "guard",
        active: true,
        createdAt: FieldValue.serverTimestamp(),
        createdBy: request.auth.uid,
      });

      return {
        uid: user.uid,
        displayName: fullName,
        phoneNumber: `+${digits}`,
      };
    } catch (error) {
      if (createdUid) {
        await getAuth().deleteUser(createdUid).catch(() => undefined);
      }

      if (error instanceof HttpsError) {
        throw error;
      }

      const code = (error as { code?: string }).code;

      if (code === "auth/email-already-exists") {
        throw new HttpsError(
          "already-exists",
          "An account already exists for this phone number."
        );
      }

      throw new HttpsError(
        "internal",
        "Could not create the Guard account."
      );
    }
  }
);
