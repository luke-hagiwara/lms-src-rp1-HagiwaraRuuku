package jp.co.sss.lms.service;

import java.text.ParseException;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;

import jp.co.sss.lms.dto.AttendanceManagementDto;
import jp.co.sss.lms.dto.LoginUserDto;
import jp.co.sss.lms.entity.TStudentAttendance;
import jp.co.sss.lms.enums.AttendanceStatusEnum;
import jp.co.sss.lms.form.AttendanceForm;
import jp.co.sss.lms.form.DailyAttendanceForm;
import jp.co.sss.lms.mapper.TStudentAttendanceMapper;
import jp.co.sss.lms.util.AttendanceUtil;
import jp.co.sss.lms.util.Constants;
import jp.co.sss.lms.util.DateUtil;
import jp.co.sss.lms.util.LoginUserUtil;
import jp.co.sss.lms.util.MessageUtil;
import jp.co.sss.lms.util.TrainingTime;

/**
 * 勤怠情報（受講生入力）サービス
 * 
 * @author 東京ITスクール
 */
@Service
public class StudentAttendanceService {

	@Autowired
	private DateUtil dateUtil;
	@Autowired
	private AttendanceUtil attendanceUtil;
	@Autowired
	private MessageUtil messageUtil;
	@Autowired
	private LoginUserUtil loginUserUtil;
	@Autowired
	private LoginUserDto loginUserDto;
	@Autowired
	private TStudentAttendanceMapper tStudentAttendanceMapper;

	/**
	 * 勤怠一覧情報取得
	 * 
	 * @param courseId
	 * @param lmsUserId
	 * @return 勤怠管理画面用DTOリスト
	 */
	public List<AttendanceManagementDto> getAttendanceManagement(Integer courseId,
			Integer lmsUserId) {

		// 勤怠管理リストの取得
		List<AttendanceManagementDto> attendanceManagementDtoList = tStudentAttendanceMapper
				.getAttendanceManagement(courseId, lmsUserId, Constants.DB_FLG_FALSE);
		for (AttendanceManagementDto dto : attendanceManagementDtoList) {
			// 中抜け時間を設定
			if (dto.getBlankTime() != null) {
				TrainingTime blankTime = attendanceUtil.calcBlankTime(dto.getBlankTime());
				dto.setBlankTimeValue(String.valueOf(blankTime));
			}
			// 遅刻早退区分判定
			AttendanceStatusEnum statusEnum = AttendanceStatusEnum.getEnum(dto.getStatus());
			if (statusEnum != null) {
				dto.setStatusDispName(statusEnum.name);
			}
		}

		return attendanceManagementDtoList;
	}

	/**
	 * 出退勤更新前のチェック
	 * 
	 * @param attendanceType
	 * @return エラーメッセージ
	 */
	public String punchCheck(Short attendanceType) {
		Date trainingDate = attendanceUtil.getTrainingDate();
		// 権限チェック
		if (!loginUserUtil.isStudent()) {
			return messageUtil.getMessage(Constants.VALID_KEY_AUTHORIZATION);
		}
		// 研修日チェック
		if (!attendanceUtil.isWorkDay(loginUserDto.getCourseId(), trainingDate)) {
			return messageUtil.getMessage(Constants.VALID_KEY_ATTENDANCE_NOTWORKDAY);
		}
		// 登録情報チェック
		TStudentAttendance tStudentAttendance = tStudentAttendanceMapper
				.findByLmsUserIdAndTrainingDate(loginUserDto.getLmsUserId(), trainingDate,
						Constants.DB_FLG_FALSE);
		switch (attendanceType) {
		case Constants.CODE_VAL_ATWORK:
			if (tStudentAttendance != null
					&& !tStudentAttendance.getTrainingStartTime().equals("")) {
				// 本日の勤怠情報は既に入力されています。直接編集してください。
				return messageUtil.getMessage(Constants.VALID_KEY_ATTENDANCE_PUNCHALREADYEXISTS);
			}
			break;
		case Constants.CODE_VAL_LEAVING:
			if (tStudentAttendance == null
					|| tStudentAttendance.getTrainingStartTime().equals("")) {
				// 出勤情報がないため退勤情報を入力出来ません。
				return messageUtil.getMessage(Constants.VALID_KEY_ATTENDANCE_PUNCHINEMPTY);
			}
			if (!tStudentAttendance.getTrainingEndTime().equals("")) {
				// 本日の勤怠情報は既に入力されています。直接編集してください。
				return messageUtil.getMessage(Constants.VALID_KEY_ATTENDANCE_PUNCHALREADYEXISTS);
			}
			TrainingTime trainingStartTime = new TrainingTime(
					tStudentAttendance.getTrainingStartTime());
			TrainingTime trainingEndTime = new TrainingTime();
			if (trainingStartTime.compareTo(trainingEndTime) > 0) {
				// 退勤時刻は出勤時刻より後でなければいけません。
				return messageUtil.getMessage(Constants.VALID_KEY_ATTENDANCE_TRAININGTIMERANGE);
			}
			break;
		}
		return null;
	}

	/**
	 * 出勤ボタン処理
	 * 
	 * @return 完了メッセージ
	 */
	public String setPunchIn() {
		// 当日日付
		Date date = new Date();
		// 本日の研修日
		Date trainingDate = attendanceUtil.getTrainingDate();
		// 現在の研修時刻
		TrainingTime trainingStartTime = new TrainingTime();
		// 遅刻早退ステータス
		AttendanceStatusEnum attendanceStatusEnum = attendanceUtil.getStatus(trainingStartTime,
				null);
		// 研修日の勤怠情報取得
		TStudentAttendance tStudentAttendance = tStudentAttendanceMapper
				.findByLmsUserIdAndTrainingDate(loginUserDto.getLmsUserId(), trainingDate,
						Constants.DB_FLG_FALSE);
		if (tStudentAttendance == null) {
			// 登録処理
			tStudentAttendance = new TStudentAttendance();
			tStudentAttendance.setLmsUserId(loginUserDto.getLmsUserId());
			tStudentAttendance.setTrainingDate(trainingDate);
			tStudentAttendance.setTrainingStartTime(trainingStartTime.toString());
			tStudentAttendance.setTrainingEndTime("");
			tStudentAttendance.setStatus(attendanceStatusEnum.code);
			tStudentAttendance.setNote("");
			tStudentAttendance.setAccountId(loginUserDto.getAccountId());
			tStudentAttendance.setDeleteFlg(Constants.DB_FLG_FALSE);
			tStudentAttendance.setFirstCreateUser(loginUserDto.getLmsUserId());
			tStudentAttendance.setFirstCreateDate(date);
			tStudentAttendance.setLastModifiedUser(loginUserDto.getLmsUserId());
			tStudentAttendance.setLastModifiedDate(date);
			tStudentAttendance.setBlankTime(null);
			tStudentAttendanceMapper.insert(tStudentAttendance);
		} else {
			// 更新処理
			tStudentAttendance.setTrainingStartTime(trainingStartTime.toString());
			tStudentAttendance.setStatus(attendanceStatusEnum.code);
			tStudentAttendance.setDeleteFlg(Constants.DB_FLG_FALSE);
			tStudentAttendance.setLastModifiedUser(loginUserDto.getLmsUserId());
			tStudentAttendance.setLastModifiedDate(date);
			tStudentAttendanceMapper.update(tStudentAttendance);
		}
		// 完了メッセージ
		return messageUtil.getMessage(Constants.PROP_KEY_ATTENDANCE_UPDATE_NOTICE);
	}

	/**
	 * 退勤ボタン処理
	 * 
	 * @return 完了メッセージ
	 */
	public String setPunchOut() {
		// 当日日付
		Date date = new Date();
		// 本日の研修日
		Date trainingDate = attendanceUtil.getTrainingDate();
		// 研修日の勤怠情報取得
		TStudentAttendance tStudentAttendance = tStudentAttendanceMapper
				.findByLmsUserIdAndTrainingDate(loginUserDto.getLmsUserId(), trainingDate,
						Constants.DB_FLG_FALSE);
		// 出退勤時刻
		TrainingTime trainingStartTime = new TrainingTime(
				tStudentAttendance.getTrainingStartTime());
		TrainingTime trainingEndTime = new TrainingTime();
		// 遅刻早退ステータス
		AttendanceStatusEnum attendanceStatusEnum = attendanceUtil.getStatus(trainingStartTime,
				trainingEndTime);
		// 更新処理
		tStudentAttendance.setTrainingEndTime(trainingEndTime.toString());
		tStudentAttendance.setStatus(attendanceStatusEnum.code);
		tStudentAttendance.setDeleteFlg(Constants.DB_FLG_FALSE);
		tStudentAttendance.setLastModifiedUser(loginUserDto.getLmsUserId());
		tStudentAttendance.setLastModifiedDate(date);
		tStudentAttendanceMapper.update(tStudentAttendance);
		// 完了メッセージ
		return messageUtil.getMessage(Constants.PROP_KEY_ATTENDANCE_UPDATE_NOTICE);
	}

	/**
	 * 勤怠フォームへ設定
	 * 
	 * @param attendanceManagementDtoList
	 * @return 勤怠編集フォーム
	 */
	public AttendanceForm setAttendanceForm(
			List<AttendanceManagementDto> attendanceManagementDtoList) {

		AttendanceForm attendanceForm = new AttendanceForm();
		attendanceForm.setAttendanceList(new ArrayList<DailyAttendanceForm>());
		attendanceForm.setLmsUserId(loginUserDto.getLmsUserId());
		attendanceForm.setUserName(loginUserDto.getUserName());
		attendanceForm.setLeaveFlg(loginUserDto.getLeaveFlg());
		attendanceForm.setBlankTimes(attendanceUtil.setBlankTime());
		// 萩原 Task26
		// プルダウンに値をセット
		attendanceForm.setHourTimes(attendanceUtil.setHourTime());
		attendanceForm.setMinuteTimes(attendanceUtil.setMinuteTime());

		// 途中退校している場合のみ設定
		if (loginUserDto.getLeaveDate() != null) {
			attendanceForm
					.setLeaveDate(dateUtil.dateToString(loginUserDto.getLeaveDate(), "yyyy-MM-dd"));
			attendanceForm.setDispLeaveDate(
					dateUtil.dateToString(loginUserDto.getLeaveDate(), "yyyy年M月d日"));
		}

		// 勤怠管理リストの件数分、日次の勤怠フォームに移し替え
		for (AttendanceManagementDto attendanceManagementDto : attendanceManagementDtoList) {
			DailyAttendanceForm dailyAttendanceForm = new DailyAttendanceForm();
			dailyAttendanceForm
					.setStudentAttendanceId(attendanceManagementDto.getStudentAttendanceId());
			dailyAttendanceForm
					.setTrainingDate(dateUtil.toString(attendanceManagementDto.getTrainingDate()));
			
			//萩原 Task26
			//出勤時間を時と分に分解してプルダウンに代入
			if (attendanceManagementDto.getTrainingStartTime() != null) {
				dailyAttendanceForm.setHourStartTime(attendanceUtil.getHour(attendanceManagementDto.getTrainingStartTime()));
				dailyAttendanceForm.setMinuteStartTime(attendanceUtil.getMinute(attendanceManagementDto.getTrainingStartTime()));
			}
			//退勤時間を時と分に分解してプルダウンに代入
			if (attendanceManagementDto.getTrainingEndTime() != null) {
				dailyAttendanceForm.setHourEndTime(attendanceUtil.getHour(attendanceManagementDto.getTrainingEndTime()));
				dailyAttendanceForm.setMinuteEndTime(attendanceUtil.getMinute(attendanceManagementDto.getTrainingEndTime()));
			}
			
			dailyAttendanceForm.setTrainingStartTime(attendanceManagementDto.getTrainingStartTime());
			dailyAttendanceForm.setTrainingEndTime(attendanceManagementDto.getTrainingEndTime());
			if (attendanceManagementDto.getBlankTime() != null) {
				dailyAttendanceForm.setBlankTime(attendanceManagementDto.getBlankTime());
				dailyAttendanceForm.setBlankTimeValue(String.valueOf(
						attendanceUtil.calcBlankTime(attendanceManagementDto.getBlankTime())));
			}
			dailyAttendanceForm.setStatus(String.valueOf(attendanceManagementDto.getStatus()));
			dailyAttendanceForm.setNote(attendanceManagementDto.getNote());
			dailyAttendanceForm.setSectionName(attendanceManagementDto.getSectionName());
			dailyAttendanceForm.setIsToday(attendanceManagementDto.getIsToday());
			dailyAttendanceForm.setDispTrainingDate(dateUtil
					.dateToString(attendanceManagementDto.getTrainingDate(), "yyyy年M月d日(E)"));
			dailyAttendanceForm.setStatusDispName(attendanceManagementDto.getStatusDispName());

			attendanceForm.getAttendanceList().add(dailyAttendanceForm);
		}

		return attendanceForm;
	}

	/**
	 * 勤怠登録・更新処理
	 * 
	 * @param attendanceForm
	 * @return 完了メッセージ
	 * @throws ParseException
	 */
	public String update(AttendanceForm attendanceForm) throws ParseException {

		Integer lmsUserId = loginUserUtil.isStudent() ? loginUserDto.getLmsUserId()
				: attendanceForm.getLmsUserId();

		// 現在の勤怠情報（受講生入力）リストを取得
		List<TStudentAttendance> tStudentAttendanceList = tStudentAttendanceMapper
				.findByLmsUserId(lmsUserId, Constants.DB_FLG_FALSE);

		// 入力された情報を更新用のエンティティに移し替え
		Date date = new Date();
		for (DailyAttendanceForm dailyAttendanceForm : attendanceForm.getAttendanceList()) {

			// 更新用エンティティ作成
			TStudentAttendance tStudentAttendance = new TStudentAttendance();
			// 日次勤怠フォームから更新用のエンティティにコピー
			BeanUtils.copyProperties(dailyAttendanceForm, tStudentAttendance);
			// 研修日付
			tStudentAttendance
					.setTrainingDate(dateUtil.parse(dailyAttendanceForm.getTrainingDate()));
			// 現在の勤怠情報リストのうち、研修日が同じものを更新用エンティティで上書き
			for (TStudentAttendance entity : tStudentAttendanceList) {
				if (entity.getTrainingDate().equals(tStudentAttendance.getTrainingDate())) {
					tStudentAttendance = entity;
					break;
				}
			}
			tStudentAttendance.setLmsUserId(lmsUserId);
			tStudentAttendance.setAccountId(loginUserDto.getAccountId());
			// 出勤時刻整形
			TrainingTime trainingStartTime = null;
			trainingStartTime = new TrainingTime(dailyAttendanceForm.getTrainingStartTime());
			tStudentAttendance.setTrainingStartTime(trainingStartTime.getFormattedString());
			// 退勤時刻整形
			TrainingTime trainingEndTime = null;
			trainingEndTime = new TrainingTime(dailyAttendanceForm.getTrainingEndTime());
			tStudentAttendance.setTrainingEndTime(trainingEndTime.getFormattedString());
			// 中抜け時間
			tStudentAttendance.setBlankTime(dailyAttendanceForm.getBlankTime());
			// 遅刻早退ステータス
			if ((trainingStartTime != null || trainingEndTime != null)
					&& !dailyAttendanceForm.getStatusDispName().equals("欠席")) {
				AttendanceStatusEnum attendanceStatusEnum = attendanceUtil
						.getStatus(trainingStartTime, trainingEndTime);
				tStudentAttendance.setStatus(attendanceStatusEnum.code);
			}
			// 備考
			tStudentAttendance.setNote(dailyAttendanceForm.getNote());
			// 更新者と更新日時
			tStudentAttendance.setLastModifiedUser(loginUserDto.getLmsUserId());
			tStudentAttendance.setLastModifiedDate(date);
			// 削除フラグ
			tStudentAttendance.setDeleteFlg(Constants.DB_FLG_FALSE);
			// 登録用Listへ追加
			tStudentAttendanceList.add(tStudentAttendance);
		}
		// 登録・更新処理
		for (TStudentAttendance tStudentAttendance : tStudentAttendanceList) {
			if (tStudentAttendance.getStudentAttendanceId() == null) {
				tStudentAttendance.setFirstCreateUser(loginUserDto.getLmsUserId());
				tStudentAttendance.setFirstCreateDate(date);
				tStudentAttendanceMapper.insert(tStudentAttendance);
			} else {
				tStudentAttendanceMapper.update(tStudentAttendance);
			}
		}
		// 完了メッセージ
		return messageUtil.getMessage(Constants.PROP_KEY_ATTENDANCE_UPDATE_NOTICE);
	}
	
	/**
	 * 未入力件数チェック
	 * @author 萩原 - Task25
	 * @param attendanceType
	 * @return 未入力件数の有無
	 */
	public boolean notEnterCheck() throws ParseException {
	    Date trainingDate = attendanceUtil.getTrainingDate();
	    // 未入力件数取得
	    int notEnterCount = tStudentAttendanceMapper.notEnterCount(loginUserDto.getLmsUserId(), trainingDate, Constants.DB_FLG_FALSE);
	    // notEnterCountの件数が0より多ければ「true」,そうでないなら「false」
	    return notEnterCount > 0;
	}
	
	/**
	 * フォーマット変更 hh:mm
	 * @author 萩原 - Task26
	 * @param attendanceType
	 * @return 出勤退勤時間 hh:mm
	 */
	public void formatConversion(AttendanceForm attendanceForm) {
		if (attendanceForm == null || attendanceForm.getAttendanceList() == null) {
            return;
        }
		// 取得件数ループ
		for (DailyAttendanceForm  dailyAttendanceForm : attendanceForm.getAttendanceList()) {

            // 出勤の「時」「分」が共に入力されている場合
            if (dailyAttendanceForm.getHourStartTime() != null && dailyAttendanceForm.getMinuteStartTime() != null) {
            	// フォーマットを変更して出勤時間にセット
            	dailyAttendanceForm.setTrainingStartTime(
                    String.format("%02d:%02d",
                    		dailyAttendanceForm.getHourStartTime(),
                    		dailyAttendanceForm.getMinuteStartTime()));
            }

            //  退勤の「時」「分」が共に入力されている場合
            if (dailyAttendanceForm.getHourEndTime() != null && dailyAttendanceForm.getMinuteEndTime() != null) {
            	// フォーマットを変更して退勤時間にセット
            	dailyAttendanceForm.setTrainingEndTime(
                    String.format("%02d:%02d",
                    	dailyAttendanceForm.getHourEndTime(),
                    	dailyAttendanceForm.getMinuteEndTime()));
            }
        }
	}
	
	/**
	 * 勤怠入力チェック
	 * @author 萩原 - Task27
	 * @param attendanceType
	 * @return エラーメッセージ
	 */
	public void updateInputCheck(AttendanceForm attendanceForm, BindingResult result) {
		if (result.hasErrors()) {
			return;
		}
		List<DailyAttendanceForm> list = attendanceForm.getAttendanceList();
		
		String message1;
		String message2;
		
		// 取得件数ループ
		for (int i = 0; i < list.size(); i++) {
			DailyAttendanceForm form = list.get(i);
			
			// 備考の文字数チェック 100文字以内
			if (form.getNote() != null && form.getNote().length() > 100) {
				message1 = messageUtil.getMessage("note"); // 備考
				message2 = messageUtil.getMessage("length"); // 100
				// 
				result.addError(new FieldError(result.getObjectName(),
						"attendanceList[" + i + "].note",messageUtil.getMessage("maxlength", new String[] { message1, message2 })));
			}
			// 出勤の「時」だけ、「分」だけといった片側未入力チェック
			if ((form.getHourStartTime() != null && form.getMinuteStartTime() == null) || (form.getHourStartTime() == null && form.getMinuteStartTime() != null)) {
				message1 = messageUtil.getMessage("startTime"); // 出勤時間
				if (form.getHourStartTime() == null) {
					// 出勤時間が正しく入力されていません
					result.addError(new FieldError(result.getObjectName(),
						"attendanceList[" + i + "].hourStartTime",messageUtil.getMessage("input.invalid", new String[] { message1 })));
				}else{
					// 出勤時間が正しく入力されていません
					result.addError(new FieldError(result.getObjectName(),
						"attendanceList[" + i + "].minuteStartTime",messageUtil.getMessage("input.invalid", new String[] { message1 })));
				}
			}
			// 退勤の「時」だけ、「分」だけといった片側未入力チェック
			if ((form.getHourEndTime() != null && form.getMinuteEndTime() == null) || (form.getHourEndTime() == null && form.getMinuteEndTime() != null)) {
				message1 = messageUtil.getMessage("endTime"); // 退勤時間
				if (form.getHourEndTime() == null) {
					// 退勤時間が正しく入力されていません
					result.addError(new FieldError(result.getObjectName(),
						"attendanceList[" + i + "].hourEndTime",messageUtil.getMessage("input.invalid", new String[] { message1 })));
				}else{
					// 退勤時間が正しく入力されていません
					result.addError(new FieldError(result.getObjectName(),
						"attendanceList[" + i + "].minuteEndTime",messageUtil.getMessage("input.invalid", new String[] { message1 })));
				}
			}
			// 出勤時間に入力なし＆退勤時間に入力ありの場合
			if ((form.getHourStartTime() == null && form.getMinuteStartTime() == null) && (form.getHourEndTime() != null && form.getMinuteEndTime() != null)) {
				// 出勤情報がないため退勤情報を入力出来ません。
				result.addError(new FieldError(result.getObjectName(),
						"attendanceList[" + i + "].hourStartTime",messageUtil.getMessage("attendance.punchInEmpty")));
				result.addError(new FieldError(result.getObjectName(),
						"attendanceList[" + i + "].minuteStartTime",""));
			}
			// 出勤時間および退勤時間の両方に入力があり
			if ((form.getHourStartTime() != null && form.getMinuteStartTime() != null) && (form.getHourEndTime() != null && form.getMinuteEndTime() != null)) {
				// 出勤時間 ＞ 退勤時間の場合
				if((form.getHourStartTime() > form.getHourEndTime()) || (form.getHourStartTime() == form.getHourEndTime() && form.getMinuteStartTime() > form.getMinuteEndTime())) {
					message1 = String.valueOf(i + 1) + "行目"; // エラーの行
					// 退勤時刻[{0}]は出勤時刻[{0}]より後でなければいけません。
					result.addError(new FieldError(result.getObjectName(),
							"attendanceList[" + i + "].hourEndTime",messageUtil.getMessage("attendance.trainingTimeRange", new String[] { message1 })));
					result.addError(new FieldError(result.getObjectName(),
							"attendanceList[" + i + "].minuteEndTime",""));
				}
				// 中抜け時間が入力されている場合
				if (form.getBlankTime() != null) {
					int start = form.getHourStartTime() * 60 + form.getMinuteStartTime(); // 出勤時間を分に(出勤時間(時)×60＋出勤時間(分))
					int end = form.getHourEndTime() * 60 + form.getMinuteEndTime(); //退勤時間を分に(退勤時間(時)×60＋退勤時間(分))
					int total = end - start; // 受講時間(分)
					// 出退勤の差分から計算される最大受講時間よりも中抜け時間が長くないかチェック
					if((form.getBlankTime() >= total)) {
						// 中抜け時間が勤務時間を超えています。
						result.addError(new FieldError(result.getObjectName(),
								"attendanceList[" + i + "].blankTime",messageUtil.getMessage("attendance.blankTimeError")));
					}
				}
			}
			// 中抜け時間が入力されている場合
			if (form.getBlankTime() != null) {
				if((form.getHourStartTime() == null && form.getMinuteStartTime() == null) && (form.getHourEndTime() == null && form.getMinuteEndTime() == null)) {
					message1 = messageUtil.getMessage("startTime"); // 出勤時間
					message2 = messageUtil.getMessage("endTime"); // 退勤時間
					// 出勤時間が正しく入力されていません。
					result.addError(new FieldError(result.getObjectName(),
							"attendanceList[" + i + "].hourStartTime",messageUtil.getMessage("input.invalid", new String[] { message1 })));
					result.addError(new FieldError(result.getObjectName(),
							"attendanceList[" + i + "].minuteStartTime",""));
					// 退勤時間が正しく入力されていません。
					result.addError(new FieldError(result.getObjectName(),
							"attendanceList[" + i + "].hourEndTime",messageUtil.getMessage("input.invalid", new String[] { message2 })));
					result.addError(new FieldError(result.getObjectName(),
							"attendanceList[" + i + "].minuteEndTime",""));
				}
			}
		}
	}
}
