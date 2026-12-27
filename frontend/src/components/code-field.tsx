/** 메일로 받은 여섯 자리 인증번호. 붙여 넣을 때 딸려 온 빈칸은 서버에서 지웁니다. */
export function CodeField() {
  return (
    <label className="block">
      인증번호
      <input
        name="code"
        required
        inputMode="numeric"
        autoComplete="one-time-code"
        pattern="\s*\d{6}\s*"
        title="숫자 여섯 자리"
        className="field tracking-widest"
      />
    </label>
  );
}
