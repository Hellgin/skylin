<?php
	require_once "TextField.php";
	class Checkbox extends TextField
	{
		private $onOff;

		/**
		 * The values this checkbox writes when it is checked and when it is not. Without them it takes the ones of the
		 * column it is bound to (ViewRow.getCheckboxValues): true and false for a boolean column, 1 and 0 for a number
		 * column, and 'Y' and 'N' for any other column, or when it is bound to none.
		 */
		function setOnOff($on, $off)
		{
			$this->onOff = array($on, $off);
			return $this;
		}

		private function getOnOff()
		{
			if ($this->onOff !== null)
			{
				return $this->onOff;
			}
			$col = $this->c('col');
			$values = $col === null ? null : $this->r()->getCheckboxValues($col);
			return $values === null ? array('Y', 'N') : $values;
		}

		// A number column reads as a float (1.0), so numbers compare as numbers; anything else must be identical.
		private function isOn($value, $on)
		{
			if (is_numeric($value) && is_numeric($on))
			{
				return $value == $on;
			}
			return $value === $on;
		}

		function render()
		{
			if (!is_null($this->rowE))
			{
				$this->setContextParam('row',eval($this->rowE));
			}
			/*
			if (java_is_null($this->c('row')))
			{
				$this->setContextParam('row',$this->c('defaultRow'));
			}
			*/
			$id = $this->getFullId();
			$checked = '';
			if ($this->isOn($this->getValue(), $this->getOnOff()[0]))
			{
				$checked = 'checked="true"';
			}
			$disabled = '';
			if (!$this->getEditable())
			{
				$disabled = 'disabled';
			}
			
			return '<input id="'.$this->getFullId().'" class="sky-check" type="checkbox" '.$checked.' '.$disabled.'>';
		}
		
		function click($linkId)
		{
			$this->setRow($linkId);
			list($on, $off) = $this->getOnOff();
			$this->valueChange($linkId, $this->isOn($this->getValue(), $on) ? $off : $on);
		}
		
		
	}
	
	if (isset($_POST['checkBoxClick'])) 
	{
		require "InitRequest.php"; 
		$s = explode('x',$_POST['checkBoxClick'],4);
		Application::getApplication($s[1])->getComponent($s[2])->click($s[3]);
		Response::send();
	}

?>