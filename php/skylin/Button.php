<?php

require_once "Component.php";
class Button extends Component
{
	private $action;
	private $textE = 'return "";';
	private $actionName;
	private $editableE;
	private $imageE1;
	private $imageE2 = 'return "";';
	private $escape = true;
	
	//deprecated
	function setAction($action)
	{
		$this->setActionE($action);
		return $this;
	}
	/**
	 * The action of the button: a string expression, or a closure whose body is used as the expression (see Expression for
	 * what a closure may contain). Either way the string is kept and eval()'d when the button is clicked, with $this the button.
	 */
	function setActionE($action)
	{
		$this->action = Expression::toExpression($action);
		return $this;
	}

	function setActionName($actionName)
	{
		$this->actionName = $actionName;
		return $this;
	}
	
	function setEditableE($e)
	{
		$this->editableE = Expression::toExpression($e);
		return $this;
	}
	
	function getEditable()
	{
		return is_null($this->editableE) || eval($this->editableE);
	}
	
	function render()
	{
		$this->setCurrentRow($this->r());
		$text = $this->getText();
		$image = $this->getImage();
		if (strlen($image) > 0)
		{
			$class = 'button_image';
		}
		else
		{
			$class = 'button';
		}
		
		$class = $this->getClasses($class);
		$style = $this->getStyle();
		if (!is_null($this->actionName))
		{
			$an = 'action_name = "x'.$this->a()->getApplicationId().'_'.$this->actionName.'"';
		}
		if (!is_null($this->editableE) && !eval($this->editableE))
		{
			$dis = 'disabled';
		}
		/*
		if (!is_null($this->getStyle()))
		{
			$style =$style.';'.$this->getStyle();
		}
		*/

		if (strlen($text) > 0)
		{
			$markup = $this->escape ? self::escapeHtml($text) : $text;
			return '<button id="x'.$this->a()->getApplicationId().'x'.$this->getId().'x'.$this->r()->getLinkId().'" '.$an.$dis.' type="button" style="'.$style.'" class = "'.$class.'" '.$this->getTitleFull().'>'.$markup.'</button>';		
		}
		else
		{
			return '<button id="x'.$this->a()->getApplicationId().'x'.$this->getId().'x'.$this->r()->getLinkId().'" '.$an.$dis.' type="button" style="'.$style.'" class = "'.$class.'" '.$this->getTitleFull().'><img src="'.self::escapeHtml($image).'"></button>';
		}
	}
	
	function getStyle()
	{
		$text = $this->getText();
		$image = $this->getImage();
		if (strlen($text) > 0 && strlen($image))
		{
			$style = 'background-image:url('.$image.');';
		}
		if (strlen($image) > 0)
		{
			//$class = 'button_image';
		}
		else
		{
			//$class = 'button';
			$style = $style.$this->c('SKYLIN_BUTTON_STYLE');
		}
		
		return $style.parent::getStyle();
	}
	
			

	
	function click($id)
	{
		$this->setContextParam('row',$this->r()->getView()->getRowByLinkId($id));
		if ((!is_null($this->editableE) && !eval($this->editableE)) || !$this->getRendered())
		{
			return;
		}
		if ($this->action != null)
		{
			eval($this->action);
		}
	}
	
	function setText($t)
	{
		$this->textE = 'return "'.$t.'";';
		return $this;
	}
	
	function setTextE($t)
	{
		$this->textE = Expression::toExpression($t);
		return $this;
	}

	/**
	 * Turns the output escaping of the button text off, for text that is HTML written by the developer (never for data
	 * from the database or from users). By default the text is escaped with Component::escapeHtml.
	 */
	function noEscape()
	{
		$this->escape = false;
		return $this;
	}
	
	function getText()
	{
		return eval($this->textE);
	}
	
	function getImage()
	{
		if (!is_null($this->imageE1))
		{
			$ret = eval($this->imageE1);
		}
		return $ret.eval($this->imageE2);
	}

	function setImage($path)
	{
		$this->imageE1 = null;
		//$this->imageE2 = 'return "'.$_SESSION['WEB_APP'].$path.'";';
		$this->imageE2 = 'return "'.$path.'";';
		return $this;
	}
	
	function setImageRel($path)
	{
		$this->imageE1 = null;
		$this->imageE2 = 'return $this->a()->getDir()."/'.$path.'";';	
		return $this;
	}
	
	function setImageRelE($pathE)
	{
		$this->imageE1 = 'return $this->a()->getDir()."/";';
		$this->imageE2 = Expression::toExpression($pathE);	
		return $this;
	}
}

if (isset($_POST['click'])) 
{
	require "InitRequest.php";
	$s = explode('x',$_POST['click'],4);
	Application::getApplication($s[1])->getComponent($s[2])->click($s[3]);
	Response::send();
}



?>