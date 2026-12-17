<?php
require_once "TextField.php";
class Date extends TextField
{
	// -1: date only; 0: hh:mm; 1: hh:mm:ss
	private $timePrecision = -1;

	/**
	 * Shows and takes a time after the date: precision 0 is hh:mm, 1 is hh:mm:ss. The column stays a Timestamp, and
	 * the calendar button also picks the time. Precision 2 (milliseconds) is reserved and not implemented.
	 */
	function includeTime($precision = 0)
	{
		$p = is_string($precision) ? trim($precision) : $precision;
		if ($p === 2 || $p === '2')
		{
			throw new Exception('Date::includeTime(2), milliseconds, is not implemented');
		}
		if ($p !== 0 && $p !== 1 && $p !== '0' && $p !== '1')
		{
			throw new Exception('Date::includeTime takes 0 (hh:mm) or 1 (hh:mm:ss)');
		}
		$this->timePrecision = (int) $p;
		return $this;
	}

	function render()
	{
		$this->autoDetermineTableCol();
		if (!is_null($this->rowE))
		{
			$this->setContextParam($this->getRowVarName(),eval($this->rowE));
		}
		$id = $this->getFullId();
		if ($this->getEditable())
		{
			$value = $this->getValue();
			$type = $this->getType($value);
			$time = $this->timePrecision < 0 ? '' : ' sk_time="'.$this->timePrecision.'"';
			return '<div id = "'.$id.'" class="sky-DateContainer">
					'.$this->getTipMarkup($id, $this->getValidationError()).'
					<input id = "'.$id.'_field" type="text" class="sky-DateField" sk_type="'.$type.'"'.$time.' name="fname" value = "'.$this->markup($value).'" '.$this->getStyleFull().'>

					</div>
							<button id="'.$id.'_calendarbutton" class="sky-calendarButton"><img src="skylin/images/calendar.png"></button>
					</div>';

		}
		else
		{
			$value = $this->getValue();
			return '<div class = "sky-RoTextField" id = "'.$id.'" '.$this->getStyleFull().'>'.$this->markup($value).'</div>';
		}
	}
	
	function getValue()
	{
		$v = parent::getValue();
		if (is_null($v) || strlen($v) == 0)
		{
			return null;
		}
		return $_SESSION['UTIL']->dateToString($v,$this->getFormat());
	}

	private function getFormat()
	{
		if ($this->timePrecision == 1)
		{
			return 'dd-MMM-yyyy HH:mm:ss';
		}
		return $this->timePrecision == 0 ? 'dd-MMM-yyyy HH:mm' : 'dd-MMM-yyyy';
	}
	
	/** Returns false when the text is not a date (or date and time), which then never reaches the row. */
	function valueChange($linkId,$value)
	{
		if (strlen($value) == 0)
		{
			parent::valueChange($linkId,null);
			return true;
		}
		if ($this->timePrecision < 0)
		{
			$v = $_SESSION['UTIL']->stringToDate($value);
		}
		else
		{
			$v = $_SESSION['UTIL']->stringToDateTime($value, $this->timePrecision);
		}
		if (java_is_null($v))
		{
			$this->setRow($linkId);
			$this->setError($this->timePrecision < 0 ? "Invalid Date Format" : "Invalid Date and Time Format",$this->getFullId());
			return false;
		}
		parent::valueChange($linkId,$v);
		if ($value != $this->getValue())
		{
			$this->refresh();
		}
		return true;
	}
}

if (isset($_POST['changeDate']))
{
	require "InitRequest.php"; 
	$s = explode('x',$_POST['changeDate'],4);
	$t = explode(',',$s[3],2);
	$value = $t[1];
	$com = Application::getApplication($s[1])->getComponent($s[2]);
	$value = $com->getFilteredInput($value);
	$read = $com->valueChange($t[0],$value);
	// Enter: TextField's linkClick would run before this file's change, so the action has its own key
	if (isset($_POST['dateEnter']) && $read && !$com->isActionOnValueChange())
	{
		$com->click($t[0]);
	}
	Response::send();
}
?>
